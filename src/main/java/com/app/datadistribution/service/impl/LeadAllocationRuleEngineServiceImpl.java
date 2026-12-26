package com.app.datadistribution.service.impl;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.dto.allocation.AllocationEvaluationResult;
import com.app.datadistribution.dto.allocation.ConsideredUserDecisionDTO;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.CrmSetting;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadAllocationAttemptLog;
import com.app.datadistribution.entity.LeadAllocationRoundRobinState;
import com.app.datadistribution.entity.LeadAllocationRule;
import com.app.datadistribution.entity.LeadAssignmentHistory;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.event.LeadAllocatedEvent;
import com.app.datadistribution.repository.CrmSettingRepository;
import com.app.datadistribution.repository.DepartmentRepository;
import com.app.datadistribution.repository.LeadAllocationAttemptLogRepository;
import com.app.datadistribution.repository.LeadAllocationRoundRobinStateRepository;
import com.app.datadistribution.repository.LeadAllocationRuleRepository;
import com.app.datadistribution.repository.LeadAssignmentHistoryRepository;
import com.app.datadistribution.repository.LeadFollowUpRepository;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.LeadStatusRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.engine.LeadDistributionEngine;
import com.app.datadistribution.service.engine.LeadDistributionEngine.UserCapacityContext;
import com.app.datadistribution.service.interfaces.ILeadAllocationRuleEngineService;
import com.app.datadistribution.service.util.LeadDepartmentResolver;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeadAllocationRuleEngineServiceImpl implements ILeadAllocationRuleEngineService {

    public static final String KEY_RULES_ENGINE_ENABLED = "LEAD_ALLOCATION_RULES_ENGINE_ENABLED";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final LeadAllocationRuleRepository ruleRepository;
    private final LeadAllocationRoundRobinStateRepository roundRobinStateRepository;
    private final LeadAllocationAttemptLogRepository attemptLogRepository;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final LeadStatusRepository leadStatusRepository;
    private final LeadFollowUpRepository leadFollowUpRepository;
    private final LeadAssignmentHistoryRepository leadAssignmentHistoryRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private CrmSettingRepository crmSettingRepository;

    private final ConcurrentHashMap<UUID, ReentrantLock> targetLocks = new ConcurrentHashMap<>();
    private Clock clock = Clock.system(BUSINESS_ZONE);

    public void setCrmSettingRepository(CrmSettingRepository crmSettingRepository) {
        this.crmSettingRepository = crmSettingRepository;
    }

    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Override
    @Transactional
    public AllocationEvaluationResult evaluateAndAllocate(Lead lead, User actor, String initiatingSource) {
        if (lead == null || lead.isDeleted()) {
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.UNALLOCATED)
                    .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                    .failureDetails("Lead is null or deleted; skipping rule allocation.")
                    .build();
        }

        if (lead.getAssignedTo() != null) {
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.SKIPPED)
                    .assignedUser(lead.getAssignedTo())
                    .assignedDepartment(lead.getDepartment())
                    .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                    .failureDetails("Lead already has an assigned owner (" + lead.getAssignedTo().getUsername() + ").")
                    .build();
        }

        if (!isRulesEngineEnabled()) {
            log.debug("Lead allocation rules engine is disabled; leaving lead {} unallocated.", lead.getLeadCode());
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.SKIPPED)
                    .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                    .failureDetails("Dynamic lead allocation rules engine is currently disabled.")
                    .build();
        }

        List<LeadAllocationRule> enabledRules = ruleRepository
                .findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc();
        List<LeadAllocationRule> matchingRules = filterMatchingRules(lead, enabledRules);

        if (matchingRules.isEmpty()) {
            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, null, AllocationAttemptStatus.NO_MATCHING_RULE, null,
                    AllocationFailureReason.NO_MATCHING_RULE,
                    "No active allocation rule matched the lead attributes.",
                    Collections.emptyList(), actor, initiatingSource);
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.NO_MATCHING_RULE)
                    .failureReason(AllocationFailureReason.NO_MATCHING_RULE)
                    .failureDetails("No active allocation rule matched the lead attributes.")
                    .attemptLog(logEntry)
                    .build();
        }

        int highestPriority = matchingRules.stream()
                .map(LeadAllocationRule::getPriority)
                .filter(Objects::nonNull)
                .min(Integer::compareTo)
                .orElse(Integer.MAX_VALUE);

        List<LeadAllocationRule> topPriorityRules = matchingRules.stream()
                .filter(r -> Objects.equals(r.getPriority(), highestPriority))
                .toList();

        int maxSpecificity = topPriorityRules.stream()
                .mapToInt(LeadAllocationRule::getSpecificityCount)
                .max()
                .orElse(0);

        List<LeadAllocationRule> resolvedCandidates = topPriorityRules.stream()
                .filter(r -> r.getSpecificityCount() == maxSpecificity)
                .toList();

        if (hasConflictingTargets(resolvedCandidates)) {
            String conflictSummary = resolvedCandidates.stream()
                    .map(r -> r.getRuleName() + " [id=" + r.getId() + ", target=" + describeTarget(r) + "]")
                    .collect(Collectors.joining("; "));
            String details = "Equal priority (" + highestPriority + ") conflict between matching rules: " + conflictSummary;
            log.warn("Allocation rule conflict for lead {}: {}", lead.getLeadCode(), details);
            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, resolvedCandidates.get(0), AllocationAttemptStatus.RULE_CONFLICT, null,
                    AllocationFailureReason.EQUAL_PRIORITY_RULE_CONFLICT,
                    details, Collections.emptyList(), actor, initiatingSource);
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.RULE_CONFLICT)
                    .matchedRule(resolvedCandidates.get(0))
                    .failureReason(AllocationFailureReason.EQUAL_PRIORITY_RULE_CONFLICT)
                    .failureDetails(details)
                    .attemptLog(logEntry)
                    .build();
        }

        LeadAllocationRule selectedRule = resolvedCandidates.get(0);
        if (selectedRule.getTargetType() == AllocationTargetType.USER) {
            return executeUserTargetRule(lead, selectedRule, actor, initiatingSource);
        } else if (selectedRule.getTargetType() == AllocationTargetType.DEPARTMENT) {
            return executeDepartmentTargetRule(lead, selectedRule, actor, initiatingSource);
        }

        String configErr = "Unsupported allocation target type: " + selectedRule.getTargetType();
        LeadAllocationAttemptLog errLog = persistAttemptLog(
                lead, selectedRule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                AllocationFailureReason.RULE_CONFIGURATION_INVALID, configErr,
                Collections.emptyList(), actor, initiatingSource);
        return AllocationEvaluationResult.builder()
                .allocated(false)
                .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                .matchedRule(selectedRule)
                .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                .failureDetails(configErr)
                .attemptLog(errLog)
                .build();
    }

    private AllocationEvaluationResult executeUserTargetRule(
            Lead lead, LeadAllocationRule rule, User actor, String initiatingSource) {

        List<User> configuredUsers = new ArrayList<>(rule.resolveEffectiveTargetUsers());
        if (configuredUsers.isEmpty()) {
            String msg = "Rule '" + rule.getRuleName() + "' has USER target type without any configured target user.";
            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                    AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                    Collections.emptyList(), actor, initiatingSource);
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                    .matchedRule(rule)
                    .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                    .failureDetails(msg)
                    .attemptLog(logEntry)
                    .build();
        }

        if (configuredUsers.size() == 1) {
            return executeSingleUserTarget(lead, rule, configuredUsers.get(0).getId(), actor, initiatingSource);
        }
        return executeMultiUserTarget(lead, rule, configuredUsers, actor, initiatingSource);
    }

    private AllocationEvaluationResult executeSingleUserTarget(
            Lead lead, LeadAllocationRule rule, UUID targetUserId, User actor, String initiatingSource) {

        ReentrantLock lock = lockFor(targetUserId);
        lock.lock();
        try {
            if (lead.getAssignedTo() != null) {
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.SKIPPED)
                        .matchedRule(rule)
                        .assignedUser(lead.getAssignedTo())
                        .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                        .failureDetails("Lead already allocated while awaiting lock.")
                        .build();
            }

            User targetUser = userRepository.findByIdForUpdate(targetUserId)
                    .or(() -> userRepository.findById(targetUserId))
                    .orElse(null);

            if (targetUser == null || targetUser.isDeleted()) {
                String msg = "Configured target user does not exist or has been deleted.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                        AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            if (!targetUser.isActive() || targetUser.isLocked()) {
                String msg = "Configured target user '" + targetUser.getUsername() + "' is inactive or locked.";
                ConsideredUserDecisionDTO decision = ConsideredUserDecisionDTO.builder()
                        .userId(targetUser.getId())
                        .username(targetUser.getUsername())
                        .fullName(formatFullName(targetUser))
                        .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                        .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                        .outcome("SKIPPED")
                        .skipReason(AllocationFailureReason.USER_INACTIVE.name())
                        .details(msg)
                        .build();
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.USER_INACTIVE, msg,
                        List.of(decision), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.USER_INACTIVE)
                        .failureDetails(msg)
                        .consideredUsers(List.of(decision))
                        .attemptLog(logEntry)
                        .build();
            }

            if (!isUserEligibleToReceiveLeads(targetUser)) {
                String msg = "Configured target user '" + targetUser.getUsername() + "' is not eligible to receive leads.";
                ConsideredUserDecisionDTO decision = ConsideredUserDecisionDTO.builder()
                        .userId(targetUser.getId())
                        .username(targetUser.getUsername())
                        .fullName(formatFullName(targetUser))
                        .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                        .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                        .outcome("SKIPPED")
                        .skipReason(AllocationFailureReason.USER_NOT_ELIGIBLE.name())
                        .details(msg)
                        .build();
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.USER_NOT_ELIGIBLE, msg,
                        List.of(decision), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.USER_NOT_ELIGIBLE)
                        .failureDetails(msg)
                        .consideredUsers(List.of(decision))
                        .attemptLog(logEntry)
                        .build();
            }

            if (rule.getTargetDepartment() != null && !userBelongsToDepartment(targetUser, rule.getTargetDepartment().getId())) {
                String msg = "Target user '" + targetUser.getUsername() + "' does not belong to configured department '"
                        + rule.getTargetDepartment().getName() + "'.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.USER_NOT_IN_CONFIGURED_DEPARTMENT, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.USER_NOT_IN_CONFIGURED_DEPARTMENT)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            Map<UUID, UserCapacityContext> capacities = loadCapacities(List.of(targetUser));
            UserCapacityContext ctx = capacities.get(targetUser.getId());
            if (ctx != null && !ctx.hasCapacity()) {
                AllocationFailureReason limitReason = mapCapacityFailureReason(ctx);
                ConsideredUserDecisionDTO decision = toConsideredDecision(targetUser, ctx, "SKIPPED", limitReason.name(), ctx.getReason());
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        limitReason, ctx.getReason(), List.of(decision), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(limitReason)
                        .failureDetails(ctx.getReason())
                        .consideredUsers(List.of(decision))
                        .attemptLog(logEntry)
                        .build();
            }

            Department resolvedDept = LeadDepartmentResolver.resolveDepartmentForUser(targetUser, lead.getDepartment());
            String historyRemark = "Auto-allocated by rule '" + rule.getRuleName() + "' (Priority " + rule.getPriority()
                    + ", Source: " + (initiatingSource != null ? initiatingSource : "SYSTEM") + ")";
            assignAndAuditLead(lead, targetUser, resolvedDept, actor, historyRemark);

            ConsideredUserDecisionDTO decision = ctx != null
                    ? toConsideredDecision(targetUser, ctx, "ALLOCATED", null, "Eligible and allocated directly by user rule.")
                    : ConsideredUserDecisionDTO.builder()
                            .userId(targetUser.getId())
                            .username(targetUser.getUsername())
                            .fullName(formatFullName(targetUser))
                            .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                            .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                            .outcome("ALLOCATED")
                            .details("Allocated directly by user rule.")
                            .build();

            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.ALLOCATED, targetUser,
                    null, null, List.of(decision), actor, initiatingSource);

            return AllocationEvaluationResult.builder()
                    .allocated(true)
                    .status(AllocationAttemptStatus.ALLOCATED)
                    .matchedRule(rule)
                    .assignedUser(targetUser)
                    .assignedDepartment(resolvedDept)
                    .consideredUsers(List.of(decision))
                    .attemptLog(logEntry)
                    .build();
        } finally {
            lock.unlock();
        }
    }

    private AllocationEvaluationResult executeMultiUserTarget(
            Lead lead, LeadAllocationRule rule, List<User> configuredUsers, User actor, String initiatingSource) {

        UUID lockKey = rule.getId() != null ? rule.getId() : configuredUsers.get(0).getId();
        ReentrantLock lock = lockFor(lockKey);
        lock.lock();
        try {
            if (lead.getAssignedTo() != null) {
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.SKIPPED)
                        .matchedRule(rule)
                        .assignedUser(lead.getAssignedTo())
                        .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                        .failureDetails("Lead already allocated while awaiting multi-user lock.")
                        .build();
            }

            Map<UUID, User> uniqueFreshUsers = new LinkedHashMap<>();
            List<ConsideredUserDecisionDTO> preDecisions = new ArrayList<>();
            for (User configured : configuredUsers) {
                if (configured == null || configured.getId() == null) continue;
                User fresh = userRepository.findByIdForUpdate(configured.getId())
                        .or(() -> userRepository.findById(configured.getId()))
                        .orElse(null);
                if (fresh == null || fresh.isDeleted()) {
                    preDecisions.add(ConsideredUserDecisionDTO.builder()
                            .userId(configured.getId())
                            .username(configured.getUsername())
                            .fullName(formatFullName(configured))
                            .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                            .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                            .outcome("SKIPPED")
                            .skipReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID.name())
                            .details("Target user no longer exists or was deleted.")
                            .build());
                    continue;
                }
                uniqueFreshUsers.putIfAbsent(fresh.getId(), fresh);
            }

            if (uniqueFreshUsers.isEmpty()) {
                String msg = "None of the configured target users exist or remain active in the system.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                        AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                        preDecisions, actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                        .failureDetails(msg)
                        .consideredUsers(preDecisions)
                        .attemptLog(logEntry)
                        .build();
            }

            List<User> orderedCandidates = new ArrayList<>(uniqueFreshUsers.values());
            orderedCandidates.sort(Comparator
                    .comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(User::getId, Comparator.nullsLast(Comparator.naturalOrder())));

            LeadAllocationRoundRobinState rrState = rule.getId() != null
                    ? roundRobinStateRepository.findByRuleIdForUpdate(rule.getId())
                            .or(() -> roundRobinStateRepository.findByRuleIdAndIsDeletedFalse(rule.getId()))
                            .orElseGet(() -> LeadAllocationRoundRobinState.builder().ruleId(rule.getId()).build())
                    : LeadAllocationRoundRobinState.builder().build();

            int startIndex = resolveRoundRobinStartIndex(orderedCandidates, rrState.getLastAssignedUser());
            Map<UUID, UserCapacityContext> capacities = loadCapacities(orderedCandidates);
            List<ConsideredUserDecisionDTO> decisions = new ArrayList<>(preDecisions);
            User selectedUser = pickNextEligibleUser(orderedCandidates, startIndex, capacities, decisions,
                    "Selected via multi-user Round Robin.");

            if (selectedUser == null) {
                String msg = "All " + orderedCandidates.size() + " selected target users for rule '"
                        + rule.getRuleName() + "' were skipped due to daily limits or eligibility restrictions.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.ALL_TARGET_USERS_SKIPPED, msg,
                        decisions, actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.ALL_TARGET_USERS_SKIPPED)
                        .failureDetails(msg)
                        .consideredUsers(decisions)
                        .attemptLog(logEntry)
                        .build();
            }

            Department resolvedDept = LeadDepartmentResolver.resolveDepartmentForUser(selectedUser, lead.getDepartment());
            String historyRemark = "Auto-allocated by multi-user rule '" + rule.getRuleName()
                    + "' (Priority " + rule.getPriority() + ", Source: "
                    + (initiatingSource != null ? initiatingSource : "SYSTEM") + ")";
            assignAndAuditLead(lead, selectedUser, resolvedDept, actor, historyRemark);

            if (rule.getId() != null) {
                rrState.setRuleId(rule.getId());
                rrState.setLastAssignedUser(selectedUser);
                rrState.setLastAssignedAt(LocalDateTime.now(clock));
                roundRobinStateRepository.save(rrState);
            }

            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.ALLOCATED, selectedUser,
                    null, null, decisions, actor, initiatingSource);

            return AllocationEvaluationResult.builder()
                    .allocated(true)
                    .status(AllocationAttemptStatus.ALLOCATED)
                    .matchedRule(rule)
                    .assignedUser(selectedUser)
                    .assignedDepartment(resolvedDept)
                    .consideredUsers(decisions)
                    .attemptLog(logEntry)
                    .build();
        } finally {
            lock.unlock();
        }
    }

    private AllocationEvaluationResult executeDepartmentTargetRule(
            Lead lead, LeadAllocationRule rule, User actor, String initiatingSource) {

        List<Department> configuredDepts = new ArrayList<>(rule.resolveEffectiveTargetDepartments());
        if (configuredDepts.isEmpty()) {
            String msg = "Rule '" + rule.getRuleName() + "' has DEPARTMENT target type without any configured department.";
            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                    AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                    Collections.emptyList(), actor, initiatingSource);
            return AllocationEvaluationResult.builder()
                    .allocated(false)
                    .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                    .matchedRule(rule)
                    .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                    .failureDetails(msg)
                    .attemptLog(logEntry)
                    .build();
        }

        if (configuredDepts.size() == 1) {
            return executeSingleDepartmentTarget(lead, rule, configuredDepts.get(0).getId(), actor, initiatingSource);
        }
        return executeMultiDepartmentTarget(lead, rule, configuredDepts, actor, initiatingSource);
    }

    private AllocationEvaluationResult executeSingleDepartmentTarget(
            Lead lead, LeadAllocationRule rule, UUID targetDeptId, User actor, String initiatingSource) {

        ReentrantLock lock = lockFor(targetDeptId);
        lock.lock();
        try {
            if (lead.getAssignedTo() != null) {
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.SKIPPED)
                        .matchedRule(rule)
                        .assignedUser(lead.getAssignedTo())
                        .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                        .failureDetails("Lead already allocated while awaiting department lock.")
                        .build();
            }

            Department targetDept = departmentRepository.findById(targetDeptId)
                    .filter(d -> !d.isDeleted())
                    .orElse(null);

            if (targetDept == null) {
                String msg = "Configured target department does not exist or has been deleted.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                        AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            if (!targetDept.isActive()) {
                String msg = "Configured target department '" + targetDept.getName() + "' is inactive.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.DEPARTMENT_INACTIVE, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.DEPARTMENT_INACTIVE)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            List<User> deptMembers = userRepository.findActiveUsersByDepartmentId(targetDeptId);
            if (deptMembers == null || deptMembers.isEmpty()) {
                String msg = "Department '" + targetDept.getName() + "' has no active users available for Round Robin allocation.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.DEPARTMENT_HAS_NO_USERS, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.DEPARTMENT_HAS_NO_USERS)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            List<User> orderedMembers = new ArrayList<>(deptMembers);
            orderedMembers.sort(Comparator
                    .comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(User::getId, Comparator.nullsLast(Comparator.naturalOrder())));

            LeadAllocationRoundRobinState rrState = roundRobinStateRepository.findByDepartmentIdForUpdate(targetDeptId)
                    .or(() -> roundRobinStateRepository.findByDepartmentIdAndIsDeletedFalse(targetDeptId))
                    .orElseGet(() -> LeadAllocationRoundRobinState.builder().department(targetDept).build());

            UUID lastAssignedUserId = rrState.getLastAssignedUser() != null ? rrState.getLastAssignedUser().getId() : null;
            int startIndex = 0;
            if (lastAssignedUserId != null) {
                for (int i = 0; i < orderedMembers.size(); i++) {
                    if (lastAssignedUserId.equals(orderedMembers.get(i).getId())) {
                        startIndex = (i + 1) % orderedMembers.size();
                        break;
                    }
                }
            }

            Map<UUID, UserCapacityContext> capacities = loadCapacities(orderedMembers);
            List<ConsideredUserDecisionDTO> decisions = new ArrayList<>();
            User selectedUser = null;

            for (int offset = 0; offset < orderedMembers.size(); offset++) {
                User candidate = orderedMembers.get((startIndex + offset) % orderedMembers.size());

                if (candidate.isDeleted() || !candidate.isActive() || candidate.isLocked()) {
                    decisions.add(ConsideredUserDecisionDTO.builder()
                            .userId(candidate.getId())
                            .username(candidate.getUsername())
                            .fullName(formatFullName(candidate))
                            .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                            .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                            .outcome("SKIPPED")
                            .skipReason(AllocationFailureReason.USER_INACTIVE.name())
                            .details("User is inactive or locked.")
                            .build());
                    continue;
                }

                if (!isUserEligibleToReceiveLeads(candidate)) {
                    decisions.add(ConsideredUserDecisionDTO.builder()
                            .userId(candidate.getId())
                            .username(candidate.getUsername())
                            .fullName(formatFullName(candidate))
                            .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                            .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                            .outcome("SKIPPED")
                            .skipReason(AllocationFailureReason.USER_NOT_ELIGIBLE.name())
                            .details("User is not eligible to receive leads.")
                            .build());
                    continue;
                }

                UserCapacityContext ctx = capacities.get(candidate.getId());
                if (ctx != null && !ctx.hasCapacity()) {
                    AllocationFailureReason limitReason = mapCapacityFailureReason(ctx);
                    decisions.add(toConsideredDecision(candidate, ctx, "SKIPPED", limitReason.name(), ctx.getReason()));
                    continue;
                }

                selectedUser = candidate;
                decisions.add(ctx != null
                        ? toConsideredDecision(candidate, ctx, "ALLOCATED", null, "Selected via department Round Robin.")
                        : ConsideredUserDecisionDTO.builder()
                                .userId(candidate.getId())
                                .username(candidate.getUsername())
                                .fullName(formatFullName(candidate))
                                .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                                .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                                .outcome("ALLOCATED")
                                .details("Selected via department Round Robin.")
                                .build());
                break;
            }

            if (selectedUser == null) {
                String msg = "All " + orderedMembers.size() + " users in department '" + targetDept.getName()
                        + "' were skipped due to daily limits or eligibility restrictions.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED, msg,
                        decisions, actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED)
                        .failureDetails(msg)
                        .consideredUsers(decisions)
                        .attemptLog(logEntry)
                        .build();
            }

            Department resolvedDept = LeadDepartmentResolver.resolveDepartmentForUser(selectedUser, targetDept);
            String historyRemark = "Auto-allocated by department rule '" + rule.getRuleName()
                    + "' (Department: " + targetDept.getName() + ", Priority " + rule.getPriority()
                    + ", Source: " + (initiatingSource != null ? initiatingSource : "SYSTEM") + ")";
            assignAndAuditLead(lead, selectedUser, resolvedDept, actor, historyRemark);

            rrState.setDepartment(targetDept);
            rrState.setLastAssignedUser(selectedUser);
            rrState.setLastAssignedAt(LocalDateTime.now(clock));
            roundRobinStateRepository.save(rrState);

            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.ALLOCATED, selectedUser,
                    null, null, decisions, actor, initiatingSource);

            return AllocationEvaluationResult.builder()
                    .allocated(true)
                    .status(AllocationAttemptStatus.ALLOCATED)
                    .matchedRule(rule)
                    .assignedUser(selectedUser)
                    .assignedDepartment(resolvedDept)
                    .consideredUsers(decisions)
                    .attemptLog(logEntry)
                    .build();
        } finally {
            lock.unlock();
        }
    }

    private AllocationEvaluationResult executeMultiDepartmentTarget(
            Lead lead, LeadAllocationRule rule, List<Department> configuredDepts, User actor, String initiatingSource) {

        UUID lockKey = rule.getId() != null ? rule.getId() : configuredDepts.get(0).getId();
        ReentrantLock lock = lockFor(lockKey);
        lock.lock();
        try {
            if (lead.getAssignedTo() != null) {
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.SKIPPED)
                        .matchedRule(rule)
                        .assignedUser(lead.getAssignedTo())
                        .failureReason(AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION)
                        .failureDetails("Lead already allocated while awaiting multi-department lock.")
                        .build();
            }

            List<Department> existingDepts = new ArrayList<>();
            List<Department> activeDepts = new ArrayList<>();
            for (Department d : configuredDepts) {
                if (d == null || d.getId() == null) continue;
                Department fresh = departmentRepository.findById(d.getId())
                        .filter(dep -> !dep.isDeleted())
                        .orElse(null);
                if (fresh != null) {
                    existingDepts.add(fresh);
                    if (fresh.isActive()) {
                        activeDepts.add(fresh);
                    }
                }
            }

            if (existingDepts.isEmpty()) {
                String msg = "None of the configured target departments exist or remain active.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.CONFIGURATION_ERROR, null,
                        AllocationFailureReason.RULE_CONFIGURATION_INVALID, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.CONFIGURATION_ERROR)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.RULE_CONFIGURATION_INVALID)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            if (activeDepts.isEmpty()) {
                String msg = "All configured target departments for rule '" + rule.getRuleName() + "' are inactive.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.DEPARTMENT_INACTIVE, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.DEPARTMENT_INACTIVE)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            Map<UUID, User> combinedMembers = new LinkedHashMap<>();
            for (Department dept : activeDepts) {
                List<User> members = userRepository.findActiveUsersByDepartmentId(dept.getId());
                if (members != null) {
                    for (User m : members) {
                        if (m != null && m.getId() != null) {
                            combinedMembers.putIfAbsent(m.getId(), m);
                        }
                    }
                }
            }

            if (combinedMembers.isEmpty()) {
                String deptNames = activeDepts.stream().map(Department::getName).collect(Collectors.joining(", "));
                String msg = "Departments [" + deptNames + "] have no active users available for Round Robin allocation.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.DEPARTMENT_HAS_NO_USERS, msg,
                        Collections.emptyList(), actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.DEPARTMENT_HAS_NO_USERS)
                        .failureDetails(msg)
                        .attemptLog(logEntry)
                        .build();
            }

            List<User> orderedMembers = new ArrayList<>(combinedMembers.values());
            orderedMembers.sort(Comparator
                    .comparing(User::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(User::getId, Comparator.nullsLast(Comparator.naturalOrder())));

            LeadAllocationRoundRobinState rrState = rule.getId() != null
                    ? roundRobinStateRepository.findByRuleIdForUpdate(rule.getId())
                            .or(() -> roundRobinStateRepository.findByRuleIdAndIsDeletedFalse(rule.getId()))
                            .orElseGet(() -> LeadAllocationRoundRobinState.builder().ruleId(rule.getId()).build())
                    : LeadAllocationRoundRobinState.builder().build();

            int startIndex = resolveRoundRobinStartIndex(orderedMembers, rrState.getLastAssignedUser());
            Map<UUID, UserCapacityContext> capacities = loadCapacities(orderedMembers);
            List<ConsideredUserDecisionDTO> decisions = new ArrayList<>();
            User selectedUser = pickNextEligibleUser(orderedMembers, startIndex, capacities, decisions,
                    "Selected via multi-department Round Robin.");

            if (selectedUser == null) {
                String deptNames = activeDepts.stream().map(Department::getName).collect(Collectors.joining(", "));
                String msg = "All " + orderedMembers.size() + " users across departments [" + deptNames
                        + "] were skipped due to daily limits or eligibility restrictions.";
                LeadAllocationAttemptLog logEntry = persistAttemptLog(
                        lead, rule, AllocationAttemptStatus.UNALLOCATED, null,
                        AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED, msg,
                        decisions, actor, initiatingSource);
                return AllocationEvaluationResult.builder()
                        .allocated(false)
                        .status(AllocationAttemptStatus.UNALLOCATED)
                        .matchedRule(rule)
                        .failureReason(AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED)
                        .failureDetails(msg)
                        .consideredUsers(decisions)
                        .attemptLog(logEntry)
                        .build();
            }

            Department preferredTargetDept = resolveTargetDepartmentForUser(selectedUser, activeDepts);
            Department resolvedDept = LeadDepartmentResolver.resolveDepartmentForUser(selectedUser, preferredTargetDept);
            String deptNames = activeDepts.stream().map(Department::getName).collect(Collectors.joining(", "));
            String historyRemark = "Auto-allocated by multi-department rule '" + rule.getRuleName()
                    + "' (Departments: " + deptNames + ", Priority " + rule.getPriority()
                    + ", Source: " + (initiatingSource != null ? initiatingSource : "SYSTEM") + ")";
            assignAndAuditLead(lead, selectedUser, resolvedDept, actor, historyRemark);

            if (rule.getId() != null) {
                rrState.setRuleId(rule.getId());
                rrState.setLastAssignedUser(selectedUser);
                rrState.setLastAssignedAt(LocalDateTime.now(clock));
                roundRobinStateRepository.save(rrState);
            }

            LeadAllocationAttemptLog logEntry = persistAttemptLog(
                    lead, rule, AllocationAttemptStatus.ALLOCATED, selectedUser,
                    null, null, decisions, actor, initiatingSource);

            return AllocationEvaluationResult.builder()
                    .allocated(true)
                    .status(AllocationAttemptStatus.ALLOCATED)
                    .matchedRule(rule)
                    .assignedUser(selectedUser)
                    .assignedDepartment(resolvedDept)
                    .consideredUsers(decisions)
                    .attemptLog(logEntry)
                    .build();
        } finally {
            lock.unlock();
        }
    }

    private int resolveRoundRobinStartIndex(List<User> orderedCandidates, User lastAssignedUser) {
        UUID lastAssignedUserId = lastAssignedUser != null ? lastAssignedUser.getId() : null;
        if (lastAssignedUserId == null || orderedCandidates.isEmpty()) {
            return 0;
        }
        for (int i = 0; i < orderedCandidates.size(); i++) {
            if (lastAssignedUserId.equals(orderedCandidates.get(i).getId())) {
                return (i + 1) % orderedCandidates.size();
            }
        }
        return 0;
    }

    private User pickNextEligibleUser(
            List<User> orderedCandidates,
            int startIndex,
            Map<UUID, UserCapacityContext> capacities,
            List<ConsideredUserDecisionDTO> decisions,
            String allocatedMessage) {
        for (int offset = 0; offset < orderedCandidates.size(); offset++) {
            User candidate = orderedCandidates.get((startIndex + offset) % orderedCandidates.size());

            if (candidate.isDeleted() || !candidate.isActive() || candidate.isLocked()) {
                decisions.add(ConsideredUserDecisionDTO.builder()
                        .userId(candidate.getId())
                        .username(candidate.getUsername())
                        .fullName(formatFullName(candidate))
                        .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                        .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                        .outcome("SKIPPED")
                        .skipReason(AllocationFailureReason.USER_INACTIVE.name())
                        .details("User is inactive or locked.")
                        .build());
                continue;
            }

            if (!isUserEligibleToReceiveLeads(candidate)) {
                decisions.add(ConsideredUserDecisionDTO.builder()
                        .userId(candidate.getId())
                        .username(candidate.getUsername())
                        .fullName(formatFullName(candidate))
                        .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                        .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                        .outcome("SKIPPED")
                        .skipReason(AllocationFailureReason.USER_NOT_ELIGIBLE.name())
                        .details("User is not eligible to receive leads.")
                        .build());
                continue;
            }

            UserCapacityContext ctx = capacities.get(candidate.getId());
            if (ctx != null && !ctx.hasCapacity()) {
                AllocationFailureReason limitReason = mapCapacityFailureReason(ctx);
                decisions.add(toConsideredDecision(candidate, ctx, "SKIPPED", limitReason.name(), ctx.getReason()));
                continue;
            }

            decisions.add(ctx != null
                    ? toConsideredDecision(candidate, ctx, "ALLOCATED", null, allocatedMessage)
                    : ConsideredUserDecisionDTO.builder()
                            .userId(candidate.getId())
                            .username(candidate.getUsername())
                            .fullName(formatFullName(candidate))
                            .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                            .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                            .outcome("ALLOCATED")
                            .details(allocatedMessage)
                            .build());
            return candidate;
        }
        return null;
    }

    private Department resolveTargetDepartmentForUser(User user, List<Department> activeDepts) {
        if (user != null && user.getDepartments() != null) {
            for (Department target : activeDepts) {
                if (user.getDepartments().stream().anyMatch(ud -> ud != null && Objects.equals(ud.getId(), target.getId()))) {
                    return target;
                }
            }
        }
        return activeDepts.isEmpty() ? null : activeDepts.get(0);
    }

    private void assignAndAuditLead(Lead lead, User selectedUser, Department resolvedDept, User actor, String remarks) {
        lead.setAssignedTo(selectedUser);
        lead.setDepartment(resolvedDept);
        Lead savedLead = leadRepository.save(lead);

        LeadAssignmentHistory history = LeadAssignmentHistory.builder()
                .lead(savedLead)
                .oldAssignedUser(null)
                .newAssignedUser(selectedUser)
                .changedByUser(actor != null ? actor : selectedUser)
                .remarks(remarks)
                .build();
        LeadAssignmentHistory savedHistory = leadAssignmentHistoryRepository.save(history);
        if (savedLead.getAssignmentHistories() != null) {
            savedLead.getAssignmentHistories().add(savedHistory);
        }

        if (eventPublisher != null) {
            String deptName = resolvedDept != null ? resolvedDept.getName() : "General Department";
            eventPublisher.publishEvent(LeadAllocatedEvent.builder()
                    .targetUserId(selectedUser.getId())
                    .allocatedByUserId(actor != null ? actor.getId() : null)
                    .allocatedCount(1)
                    .departmentName(deptName)
                    .allocationTime(LocalDateTime.now(clock))
                    .batchId(UUID.randomUUID().toString())
                    .build());
        }
    }

    private List<LeadAllocationRule> filterMatchingRules(Lead lead, List<LeadAllocationRule> rules) {
        if (rules == null || rules.isEmpty()) {
            return Collections.emptyList();
        }
        Set<UUID> leadCourseIds = new HashSet<>();
        if (lead.getCourse() != null && lead.getCourse().getId() != null) {
            leadCourseIds.add(lead.getCourse().getId());
        }
        if (lead.getInterestedCourses() != null) {
            for (Course c : lead.getInterestedCourses()) {
                if (c != null && c.getId() != null) {
                    leadCourseIds.add(c.getId());
                }
            }
        }

        Set<UUID> leadProgramIds = resolveLeadProgramIds(lead);

        Set<UUID> leadSourceIds = new HashSet<>();
        if (lead.getLeadSources() != null) {
            for (LeadSource src : lead.getLeadSources()) {
                if (src != null && src.getId() != null) {
                    leadSourceIds.add(src.getId());
                }
            }
        }

        UUID leadGradeId = lead.getGrade() != null ? lead.getGrade().getId() : null;
        Set<UUID> leadCourseTypeIds = resolveLeadCourseTypeIds(lead);
        UUID leadBoardId = lead.getBoard() != null ? lead.getBoard().getId() : null;
        UUID leadStreamId = lead.getStream() != null ? lead.getStream().getId() : null;

        List<LeadAllocationRule> matched = new ArrayList<>();
        for (LeadAllocationRule rule : rules) {
            if (rule == null || rule.isDeleted() || !rule.isEnabled()) {
                continue;
            }
            if (!matchesAny(rule.resolveEffectivePrograms(), Program::getId, leadProgramIds)) {
                continue;
            }
            if (!matchesAny(rule.resolveEffectiveCourses(), Course::getId, leadCourseIds)) {
                continue;
            }
            if (!matchesAny(rule.resolveEffectiveLeadSources(), LeadSource::getId, leadSourceIds)) {
                continue;
            }
            if (!matchesSingleOrEmpty(rule.resolveEffectiveGrades(), Grade::getId, leadGradeId)) {
                continue;
            }
            if (!matchesAny(rule.resolveEffectiveCourseTypes(), CourseType::getId, leadCourseTypeIds)) {
                continue;
            }
            if (!matchesSingleOrEmpty(rule.resolveEffectiveBoards(), Board::getId, leadBoardId)) {
                continue;
            }
            if (!matchesSingleOrEmpty(rule.resolveEffectiveStreams(), Stream::getId, leadStreamId)) {
                continue;
            }
            matched.add(rule);
        }
        return matched;
    }

    private <T> boolean matchesAny(
            Set<T> ruleConditions,
            java.util.function.Function<T, UUID> idFn,
            Set<UUID> leadIds) {
        if (ruleConditions == null || ruleConditions.isEmpty()) {
            return true; // Wildcard
        }
        if (leadIds == null || leadIds.isEmpty()) {
            return false;
        }
        for (T cond : ruleConditions) {
            UUID condId = cond != null ? idFn.apply(cond) : null;
            if (condId != null && leadIds.contains(condId)) {
                return true; // OR within the same condition category
            }
        }
        return false;
    }

    private <T> boolean matchesSingleOrEmpty(
            Set<T> ruleConditions,
            java.util.function.Function<T, UUID> idFn,
            UUID leadId) {
        if (ruleConditions == null || ruleConditions.isEmpty()) {
            return true; // Wildcard
        }
        if (leadId == null) {
            return false;
        }
        for (T cond : ruleConditions) {
            UUID condId = cond != null ? idFn.apply(cond) : null;
            if (leadId.equals(condId)) {
                return true; // OR within the same condition category
            }
        }
        return false;
    }

    private Set<UUID> resolveLeadProgramIds(Lead lead) {
        Set<UUID> ids = new HashSet<>();
        if (lead.getProgram() != null && lead.getProgram().getId() != null) {
            ids.add(lead.getProgram().getId());
        }
        if (lead.getPrograms() != null) {
            for (Program p : lead.getPrograms()) {
                if (p != null && p.getId() != null) {
                    ids.add(p.getId());
                }
            }
        }
        // Derive from course -> programs when explicit lead program fields are absent
        if (ids.isEmpty()) {
            if (lead.getCourse() != null && lead.getCourse().getPrograms() != null) {
                for (Program p : lead.getCourse().getPrograms()) {
                    if (p != null && p.getId() != null) {
                        ids.add(p.getId());
                    }
                }
            }
            if (lead.getInterestedCourses() != null) {
                for (Course c : lead.getInterestedCourses()) {
                    if (c != null && c.getPrograms() != null) {
                        for (Program p : c.getPrograms()) {
                            if (p != null && p.getId() != null) {
                                ids.add(p.getId());
                            }
                        }
                    }
                }
            }
        }
        return ids;
    }

    private Set<UUID> resolveLeadCourseTypeIds(Lead lead) {
        Set<UUID> ids = new HashSet<>();
        if (lead.getCourseType() != null && lead.getCourseType().getId() != null) {
            ids.add(lead.getCourseType().getId());
        } else {
            if (lead.getCourse() != null && lead.getCourse().getCourseType() != null
                    && lead.getCourse().getCourseType().getId() != null) {
                ids.add(lead.getCourse().getCourseType().getId());
            }
            if (lead.getInterestedCourses() != null) {
                for (Course c : lead.getInterestedCourses()) {
                    if (c != null && c.getCourseType() != null && c.getCourseType().getId() != null) {
                        ids.add(c.getCourseType().getId());
                    }
                }
            }
        }
        return ids;
    }

    private boolean hasConflictingTargets(List<LeadAllocationRule> rules) {
        if (rules == null || rules.size() <= 1) {
            return false;
        }
        LeadAllocationRule first = rules.get(0);
        for (int i = 1; i < rules.size(); i++) {
            if (!hasSameTarget(first, rules.get(i))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasSameTarget(LeadAllocationRule a, LeadAllocationRule b) {
        if (a.getTargetType() != b.getTargetType()) {
            return false;
        }
        if (a.getTargetType() == AllocationTargetType.USER) {
            Set<UUID> aUsers = a.resolveEffectiveTargetUsers().stream()
                    .map(User::getId).filter(Objects::nonNull).collect(Collectors.toSet());
            Set<UUID> bUsers = b.resolveEffectiveTargetUsers().stream()
                    .map(User::getId).filter(Objects::nonNull).collect(Collectors.toSet());
            return Objects.equals(aUsers, bUsers);
        }
        Set<UUID> aDepts = a.resolveEffectiveTargetDepartments().stream()
                .map(Department::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<UUID> bDepts = b.resolveEffectiveTargetDepartments().stream()
                .map(Department::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        return Objects.equals(aDepts, bDepts);
    }

    private String describeTarget(LeadAllocationRule rule) {
        if (rule.getTargetType() == AllocationTargetType.USER) {
            Set<User> users = rule.resolveEffectiveTargetUsers();
            return users.isEmpty() ? "USER:null" : "USER:[" + users.stream()
                    .map(User::getUsername).collect(Collectors.joining(", ")) + "]";
        }
        Set<Department> depts = rule.resolveEffectiveTargetDepartments();
        return depts.isEmpty() ? "DEPARTMENT:null" : "DEPARTMENT:[" + depts.stream()
                .map(Department::getName).collect(Collectors.joining(", ")) + "]";
    }

    private Map<UUID, UserCapacityContext> loadCapacities(List<User> users) {
        if (users == null || users.isEmpty()) {
            return Collections.emptyMap();
        }
        List<UUID> userIds = users.stream().map(User::getId).filter(Objects::nonNull).toList();
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }

        UUID rawStatusId = leadStatusRepository.findByCodeIgnoreCase("RAW")
                .map(LeadStatus::getId)
                .or(() -> leadStatusRepository.findByNameIgnoreCase("Raw").map(LeadStatus::getId))
                .orElse(null);

        LocalDate today = LocalDate.now(clock);
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();

        Map<UUID, Long> followUpsMap = new HashMap<>();
        List<Object[]> followUpRows = leadFollowUpRepository.countActiveTodayFollowUpsGroupedByUserIds(
                userIds, todayStart, tomorrowStart);
        if (followUpRows != null) {
            for (Object[] row : followUpRows) {
                if (row[0] != null && row[1] != null) {
                    followUpsMap.put((UUID) row[0], ((Number) row[1]).longValue());
                }
            }
        }

        Map<UUID, Long> rawLeadsMap = new HashMap<>();
        if (rawStatusId != null) {
            List<Object[]> rawRows = leadRepository.countCurrentRawLeadsGroupedByUserIds(userIds, rawStatusId);
            if (rawRows != null) {
                for (Object[] row : rawRows) {
                    if (row[0] != null && row[1] != null) {
                        rawLeadsMap.put((UUID) row[0], ((Number) row[1]).longValue());
                    }
                }
            }
        }

        Map<UUID, UserCapacityContext> result = new HashMap<>();
        for (User u : users) {
            int followups = followUpsMap.getOrDefault(u.getId(), 0L).intValue();
            int rawLeads = rawLeadsMap.getOrDefault(u.getId(), 0L).intValue();
            result.put(u.getId(), new UserCapacityContext(
                    u, followups, rawLeads,
                    LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS,
                    LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS));
        }
        return result;
    }

    private AllocationFailureReason mapCapacityFailureReason(UserCapacityContext ctx) {
        if ("EXCEEDED_BOTH_LIMITS".equals(ctx.getStatus())) {
            return AllocationFailureReason.BOTH_DAILY_LIMITS_REACHED;
        }
        if ("EXCEEDED_FOLLOWUP_LIMIT".equals(ctx.getStatus())) {
            return AllocationFailureReason.FOLLOWUP_DAILY_LIMIT_REACHED;
        }
        if ("EXCEEDED_RAW_LIMIT".equals(ctx.getStatus())) {
            return AllocationFailureReason.RAW_DAILY_LIMIT_REACHED;
        }
        return AllocationFailureReason.OTHER_EXISTING_ALLOCATION_RESTRICTION;
    }

    private ConsideredUserDecisionDTO toConsideredDecision(
            User user, UserCapacityContext ctx, String outcome, String skipReason, String details) {
        return ConsideredUserDecisionDTO.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .fullName(formatFullName(user))
                .todayFollowUpsCount(ctx.getTodayFollowupsCount())
                .followUpLimit(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                .currentRawLeadsCount(ctx.getCurrentRawLeadsCount())
                .rawLimit(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                .outcome(outcome)
                .skipReason(skipReason)
                .details(details)
                .build();
    }

    private boolean isUserEligibleToReceiveLeads(User user) {
        if (user == null || user.isDeleted() || !user.isActive() || user.isLocked()) {
            return false;
        }
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            return true;
        }
        for (Role r : user.getRoles()) {
            if (r == null || r.getName() == null) continue;
            String rn = r.getName().trim().toUpperCase(Locale.ROOT);
            if ("COUNSELOR".equals(rn) || "HOD".equals(rn) || "USER".equals(rn)) {
                return true;
            }
        }
        return false;
    }

    private boolean userBelongsToDepartment(User user, UUID departmentId) {
        if (user == null || departmentId == null || user.getDepartments() == null) {
            return false;
        }
        return user.getDepartments().stream()
                .anyMatch(d -> d != null && !d.isDeleted() && departmentId.equals(d.getId()));
    }

    private boolean isRulesEngineEnabled() {
        if (crmSettingRepository == null) {
            return true;
        }
        return crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_RULES_ENGINE_ENABLED)
                .map(CrmSetting::getSettingValue)
                .map(val -> !"false".equalsIgnoreCase(val.trim()))
                .orElse(true);
    }

    private LeadAllocationAttemptLog persistAttemptLog(
            Lead lead,
            LeadAllocationRule rule,
            AllocationAttemptStatus resultStatus,
            User assignedUser,
            AllocationFailureReason failureReason,
            String failureDetails,
            List<ConsideredUserDecisionDTO> consideredUsers,
            User actor,
            String initiatingSource) {

        List<LeadSource> orderedSources = lead.getOrderedLeadSources();
        LeadSource primarySource = (orderedSources != null && !orderedSources.isEmpty())
                ? orderedSources.get(0)
                : null;
        Course primaryCourse = lead.getCourse() != null
                ? lead.getCourse()
                : (lead.getInterestedCourses() != null && !lead.getInterestedCourses().isEmpty()
                        ? lead.getInterestedCourses().iterator().next()
                        : null);
        Program primaryProgram = lead.getProgram() != null
                ? lead.getProgram()
                : (lead.getPrograms() != null && !lead.getPrograms().isEmpty()
                        ? lead.getPrograms().iterator().next()
                        : null);
        com.app.datadistribution.entity.CourseType effectiveCourseType = lead.getCourseType() != null
                ? lead.getCourseType()
                : (primaryCourse != null ? primaryCourse.getCourseType() : null);

        String consideredJson = null;
        int skippedCount = 0;
        if (consideredUsers != null && !consideredUsers.isEmpty()) {
            skippedCount = (int) consideredUsers.stream()
                    .filter(u -> "SKIPPED".equalsIgnoreCase(u.getOutcome()))
                    .count();
            try {
                consideredJson = OBJECT_MAPPER.writeValueAsString(consideredUsers);
            } catch (Exception e) {
                log.warn("Failed to serialize considered users list for allocation log: {}", e.getMessage());
            }
        }

        Set<User> ruleUsers = rule != null ? rule.resolveEffectiveTargetUsers() : Collections.emptySet();
        Set<Department> ruleDepts = rule != null ? rule.resolveEffectiveTargetDepartments() : Collections.emptySet();
        UUID logTargetUserId = ruleUsers.size() == 1 ? ruleUsers.iterator().next().getId() : null;
        String logTargetUserName = ruleUsers.isEmpty() ? null
                : truncate500(ruleUsers.stream().map(this::formatFullName).collect(Collectors.joining(", ")));
        UUID logTargetDeptId = ruleDepts.size() == 1 ? ruleDepts.iterator().next().getId() : null;
        String logTargetDeptName = ruleDepts.isEmpty() ? null
                : truncate500(ruleDepts.stream().map(Department::getName).collect(Collectors.joining(", ")));

        LeadAllocationAttemptLog attemptLog = LeadAllocationAttemptLog.builder()
                .leadId(lead.getId())
                .leadCode(lead.getLeadCode())
                .leadSourceId(primarySource != null ? primarySource.getId() : null)
                .leadSourceName(primarySource != null ? primarySource.getName() : null)
                .courseId(primaryCourse != null ? primaryCourse.getId() : null)
                .courseName(primaryCourse != null ? primaryCourse.getCourseName() : null)
                .programId(primaryProgram != null ? primaryProgram.getId() : null)
                .programName(primaryProgram != null ? primaryProgram.getName() : null)
                .boardId(lead.getBoard() != null ? lead.getBoard().getId() : null)
                .boardName(lead.getBoard() != null ? lead.getBoard().getName() : null)
                .gradeId(lead.getGrade() != null ? lead.getGrade().getId() : null)
                .gradeName(lead.getGrade() != null ? lead.getGrade().getName() : null)
                .courseTypeId(effectiveCourseType != null ? effectiveCourseType.getId() : null)
                .courseTypeName(effectiveCourseType != null ? effectiveCourseType.getName() : null)
                .streamId(lead.getStream() != null ? lead.getStream().getId() : null)
                .streamName(lead.getStream() != null ? lead.getStream().getName() : null)
                .matchingRuleId(rule != null ? rule.getId() : null)
                .matchingRuleName(rule != null ? rule.getRuleName() : null)
                .matchingRulePriority(rule != null ? rule.getPriority() : null)
                .targetType(rule != null ? rule.getTargetType() : null)
                .targetUserId(logTargetUserId)
                .targetUserName(logTargetUserName)
                .targetDepartmentId(logTargetDeptId)
                .targetDepartmentName(logTargetDeptName)
                .attemptTime(LocalDateTime.now(clock))
                .resultStatus(resultStatus)
                .assignedUserId(assignedUser != null ? assignedUser.getId() : null)
                .assignedUserName(assignedUser != null ? formatFullName(assignedUser) : null)
                .failureReason(failureReason)
                .failureDetails(failureDetails)
                .consideredUsersJson(consideredJson)
                .skippedUsersCount(skippedCount)
                .initiatingSource(initiatingSource != null ? initiatingSource : "SYSTEM")
                .initiatingActor(actor != null ? actor.getUsername() : "SYSTEM")
                .build();

        return attemptLogRepository.save(attemptLog);
    }

    private String formatFullName(User user) {
        if (user == null) return null;
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return !full.isEmpty() ? full : user.getUsername();
    }

    private String truncate500(String s) {
        if (s == null || s.length() <= 500) return s;
        return s.substring(0, 497) + "...";
    }

    private ReentrantLock lockFor(UUID key) {
        return targetLocks.computeIfAbsent(key, ignored -> new ReentrantLock());
    }
}
