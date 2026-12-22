package com.app.datadistribution.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.allocation.AllocationAttemptLogResponse;
import com.app.datadistribution.dto.allocation.AllocationEngineConfigResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleRequest;
import com.app.datadistribution.dto.allocation.AllocationRuleResponse;
import com.app.datadistribution.dto.allocation.ConsideredUserDecisionDTO;
import com.app.datadistribution.dto.allocation.UpdateAllocationEngineConfigRequest;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.CrmSetting;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.LeadAllocationAttemptLog;
import com.app.datadistribution.entity.LeadAllocationRule;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseTypeRepository;
import com.app.datadistribution.repository.CrmSettingRepository;
import com.app.datadistribution.repository.DepartmentRepository;
import com.app.datadistribution.repository.GradeRepository;
import com.app.datadistribution.repository.LeadAllocationAttemptLogRepository;
import com.app.datadistribution.repository.LeadAllocationRuleRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.StreamRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.engine.LeadDistributionEngine;
import com.app.datadistribution.service.interfaces.ILeadAllocationRuleService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeadAllocationRuleServiceImpl implements ILeadAllocationRuleService {

    private static final Set<String> ALLOWED_RULE_SORT_FIELDS = Set.of(
            "priority", "ruleName", "enabled", "targetType", "createdAt", "updatedAt");
    private static final Set<String> ALLOWED_LOG_SORT_FIELDS = Set.of(
            "attemptTime", "resultStatus", "failureReason", "leadCode", "matchingRulePriority", "createdAt");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final LeadAllocationRuleRepository ruleRepository;
    private final LeadAllocationAttemptLogRepository attemptLogRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CourseRepository courseRepository;
    private final LeadSourceRepository leadSourceRepository;
    private final GradeRepository gradeRepository;
    private final CourseTypeRepository courseTypeRepository;
    private final StreamRepository streamRepository;

    @Autowired(required = false)
    private CrmSettingRepository crmSettingRepository;

    public void setCrmSettingRepository(CrmSettingRepository crmSettingRepository) {
        this.crmSettingRepository = crmSettingRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<AllocationRuleResponse> getRules(
            int page,
            int size,
            String sortBy,
            String sortDir,
            String search,
            Boolean enabled,
            AllocationTargetType targetType,
            UUID courseId,
            UUID leadSourceId,
            UUID gradeId,
            UUID courseTypeId,
            UUID streamId) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSortBy = ALLOWED_RULE_SORT_FIELDS.contains(sortBy) ? sortBy : "priority";
        Sort.Direction direction = "DESC".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Sort sort = Sort.by(direction, safeSortBy).and(Sort.by(Sort.Direction.ASC, "createdAt"));
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Specification<LeadAllocationRule> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("ruleName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)));
            }
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            if (targetType != null) {
                predicates.add(cb.equal(root.get("targetType"), targetType));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (leadSourceId != null) {
                predicates.add(cb.equal(root.get("leadSource").get("id"), leadSourceId));
            }
            if (gradeId != null) {
                predicates.add(cb.equal(root.get("grade").get("id"), gradeId));
            }
            if (courseTypeId != null) {
                predicates.add(cb.equal(root.get("courseType").get("id"), courseTypeId));
            }
            if (streamId != null) {
                predicates.add(cb.equal(root.get("stream").get("id"), streamId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<LeadAllocationRule> pageResult = ruleRepository.findAll(spec, pageable);
        List<AllocationRuleResponse> content = pageResult.getContent().stream()
                .map(this::toRuleResponse)
                .toList();
        return PageResponseDTO.of(content, pageResult);
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationRuleResponse getRuleById(UUID id) {
        LeadAllocationRule rule = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        return toRuleResponse(rule);
    }

    @Override
    @Transactional
    public AllocationRuleResponse createRule(AllocationRuleRequest request) throws BadRequestException {
        LeadAllocationRule rule = new LeadAllocationRule();
        applyAndValidateRuleRequest(rule, request, null);
        rule.setCreatedBy(resolveCurrentActor());
        rule.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(rule);
        log.info("Created lead allocation rule '{}' (id={}, priority={}, targetType={})",
                saved.getRuleName(), saved.getId(), saved.getPriority(), saved.getTargetType());
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public AllocationRuleResponse updateRule(UUID id, AllocationRuleRequest request) throws BadRequestException {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        applyAndValidateRuleRequest(existing, request, id);
        existing.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(existing);
        log.info("Updated lead allocation rule '{}' (id={}, priority={}, enabled={})",
                saved.getRuleName(), saved.getId(), saved.getPriority(), saved.isEnabled());
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public AllocationRuleResponse toggleRuleStatus(UUID id, boolean enabled) {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        existing.setEnabled(enabled);
        existing.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(existing);
        log.info("Toggled allocation rule '{}' (id={}) enabled={}", saved.getRuleName(), saved.getId(), enabled);
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public void deleteRule(UUID id) {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        existing.setDeleted(true);
        existing.setEnabled(false);
        existing.setUpdatedBy(resolveCurrentActor());
        ruleRepository.saveAndFlush(existing);
        log.info("Deleted allocation rule '{}' (id={})", existing.getRuleName(), existing.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<AllocationAttemptLogResponse> getAttemptLogs(
            int page,
            int size,
            String sortBy,
            String sortDir,
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSortBy = ALLOWED_LOG_SORT_FIELDS.contains(sortBy) ? sortBy : "attemptTime";
        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, safeSortBy));

        Specification<LeadAllocationAttemptLog> spec = buildAttemptLogSpecification(
                fromDate, toDate, leadId, search, leadSourceId, courseId,
                departmentId, userId, ruleId, resultStatus, failureReason);

        Page<LeadAllocationAttemptLog> pageResult = attemptLogRepository.findAll(spec, pageable);
        List<AllocationAttemptLogResponse> content = pageResult.getContent().stream()
                .map(this::toLogResponse)
                .toList();
        return PageResponseDTO.of(content, pageResult);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportAttemptLogsCsv(
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        Specification<LeadAllocationAttemptLog> spec = buildAttemptLogSpecification(
                fromDate, toDate, leadId, search, leadSourceId, courseId,
                departmentId, userId, ruleId, resultStatus, failureReason);

        List<LeadAllocationAttemptLog> logs = attemptLogRepository.findAll(
                spec, PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "attemptTime"))).getContent();

        StringBuilder sb = new StringBuilder();
        sb.append("Attempt Time,Lead Code,Source,Course,Grade,Course Type,Stream,Matching Rule,Priority,Target Type,Target User,Target Department,Result Status,Assigned User,Failure Reason,Skipped Users,Details\n");
        for (LeadAllocationAttemptLog entry : logs) {
            sb.append(csvCell(entry.getAttemptTime() != null ? entry.getAttemptTime().toString() : "")).append(',')
                    .append(csvCell(entry.getLeadCode())).append(',')
                    .append(csvCell(entry.getLeadSourceName())).append(',')
                    .append(csvCell(entry.getCourseName())).append(',')
                    .append(csvCell(entry.getGradeName())).append(',')
                    .append(csvCell(entry.getCourseTypeName())).append(',')
                    .append(csvCell(entry.getStreamName())).append(',')
                    .append(csvCell(entry.getMatchingRuleName())).append(',')
                    .append(csvCell(entry.getMatchingRulePriority() != null ? entry.getMatchingRulePriority().toString() : "")).append(',')
                    .append(csvCell(entry.getTargetType() != null ? entry.getTargetType().name() : "")).append(',')
                    .append(csvCell(entry.getTargetUserName())).append(',')
                    .append(csvCell(entry.getTargetDepartmentName())).append(',')
                    .append(csvCell(entry.getResultStatus() != null ? entry.getResultStatus().name() : "")).append(',')
                    .append(csvCell(entry.getAssignedUserName())).append(',')
                    .append(csvCell(entry.getFailureReason() != null ? entry.getFailureReason().name() : "")).append(',')
                    .append(csvCell(entry.getSkippedUsersCount() != null ? entry.getSkippedUsersCount().toString() : "0")).append(',')
                    .append(csvCell(entry.getFailureDetails())).append('\n');
        }
        return sb.toString();
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationEngineConfigResponse getConfiguration() {
        CrmSetting setting = crmSettingRepository != null
                ? crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
                        LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED).orElse(null)
                : null;
        boolean enabled = setting == null || setting.getSettingValue() == null
                || !"false".equalsIgnoreCase(setting.getSettingValue().trim());
        return AllocationEngineConfigResponse.builder()
                .rulesEngineEnabled(enabled)
                .maxDailyFollowUps(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                .maxCurrentRawLeads(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                .updatedAt(setting != null ? setting.getUpdatedAt() : null)
                .updatedBy(setting != null ? setting.getUpdatedBy() : null)
                .build();
    }

    @Override
    @Transactional
    public AllocationEngineConfigResponse updateConfiguration(UpdateAllocationEngineConfigRequest request)
            throws BadRequestException {
        if (request == null || request.getRulesEngineEnabled() == null) {
            throw new BadRequestException("rulesEngineEnabled value is required.");
        }
        if (crmSettingRepository == null) {
            throw new BadRequestException("CRM settings repository is unavailable.");
        }
        String actor = resolveCurrentActor();
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
                        LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
                .orElseGet(() -> CrmSetting.builder()
                        .settingKey(LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
                        .description("Controls whether the dynamic CRM lead auto-allocation rules engine evaluates incoming unallocated leads.")
                        .build());
        setting.setSettingValue(String.valueOf(request.getRulesEngineEnabled()));
        setting.setUpdatedBy(actor);
        if (setting.getCreatedBy() == null) {
            setting.setCreatedBy(actor);
        }
        CrmSetting saved = crmSettingRepository.saveAndFlush(setting);

        return AllocationEngineConfigResponse.builder()
                .rulesEngineEnabled(request.getRulesEngineEnabled())
                .maxDailyFollowUps(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                .maxCurrentRawLeads(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                .updatedAt(saved.getUpdatedAt())
                .updatedBy(saved.getUpdatedBy())
                .build();
    }

    private void applyAndValidateRuleRequest(LeadAllocationRule rule, AllocationRuleRequest request, UUID excludingRuleId)
            throws BadRequestException {
        if (request == null) {
            throw new BadRequestException("Allocation rule payload cannot be null.");
        }
        String ruleName = request.getRuleName() != null ? request.getRuleName().trim() : "";
        if (ruleName.isEmpty()) {
            throw new BadRequestException("Rule name is required.");
        }
        if (request.getPriority() == null || request.getPriority() < 1) {
            throw new BadRequestException("Priority must be an integer >= 1.");
        }
        if (request.getTargetType() == null) {
            throw new BadRequestException("Allocation target type (USER or DEPARTMENT) is required.");
        }

        User primaryUser = null;
        Set<User> targetUsers = new LinkedHashSet<>();
        Department primaryDepartment = null;
        Set<Department> targetDepartments = new LinkedHashSet<>();

        if (request.getTargetType() == AllocationTargetType.USER) {
            List<UUID> requestedUserIds = request.resolveEffectiveTargetUserIds();
            if (requestedUserIds.isEmpty()) {
                throw new BadRequestException("At least one target user ID is required when target type is USER.");
            }
            for (UUID uid : requestedUserIds) {
                User resolvedUser = userRepository.findById(uid)
                        .filter(u -> !u.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Target user not found with id: " + uid));
                if (!resolvedUser.isActive() || resolvedUser.isLocked()) {
                    throw new BadRequestException("Target user '" + resolvedUser.getUsername() + "' is inactive or locked.");
                }
                if (!isEligibleLeadReceiver(resolvedUser)) {
                    throw new BadRequestException("Target user '" + resolvedUser.getUsername() + "' does not have a lead-receiving role.");
                }
                targetUsers.add(resolvedUser);
            }
            if (targetUsers.size() == 1) {
                primaryUser = targetUsers.iterator().next();
            }
        } else if (request.getTargetType() == AllocationTargetType.DEPARTMENT) {
            List<UUID> requestedDeptIds = request.resolveEffectiveTargetDepartmentIds();
            if (requestedDeptIds.isEmpty()) {
                throw new BadRequestException("At least one target department ID is required when target type is DEPARTMENT.");
            }
            for (UUID did : requestedDeptIds) {
                Department resolvedDept = departmentRepository.findById(did)
                        .filter(d -> !d.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Target department not found with id: " + did));
                if (!resolvedDept.isActive()) {
                    throw new BadRequestException("Target department '" + resolvedDept.getName() + "' is inactive.");
                }
                targetDepartments.add(resolvedDept);
            }
            if (targetDepartments.size() == 1) {
                primaryDepartment = targetDepartments.iterator().next();
            }
        }

        Course course = resolveOptionalCourse(request.getCourseId());
        LeadSource leadSource = resolveOptionalLeadSource(request.getLeadSourceId());
        Grade grade = resolveOptionalGrade(request.getGradeId());
        CourseType courseType = resolveOptionalCourseType(request.getCourseTypeId());
        Stream stream = resolveOptionalStream(request.getStreamId());

        List<LeadAllocationRule> existingRules = ruleRepository.findByIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc();
        for (LeadAllocationRule other : existingRules) {
            if (other == null || Objects.equals(other.getId(), excludingRuleId)) {
                continue;
            }
            if (other.getRuleName() != null && other.getRuleName().trim().equalsIgnoreCase(ruleName)) {
                throw new BadRequestException("An allocation rule with name '" + ruleName + "' already exists.");
            }
            boolean sameConditions = Objects.equals(extractCourseId(other), request.getCourseId())
                    && Objects.equals(extractSourceId(other), request.getLeadSourceId())
                    && Objects.equals(extractGradeId(other), request.getGradeId())
                    && Objects.equals(extractCourseTypeId(other), request.getCourseTypeId())
                    && Objects.equals(extractStreamId(other), request.getStreamId());
            if (sameConditions && Objects.equals(other.getPriority(), request.getPriority())) {
                throw new BadRequestException(
                        "Duplicate rule configuration: rule '" + other.getRuleName()
                                + "' already uses the exact same conditions at priority " + request.getPriority() + ".");
            }
        }

        rule.setRuleName(ruleName);
        rule.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        rule.setEnabled(request.getEnabled() == null || request.getEnabled());
        rule.setPriority(request.getPriority());
        rule.setTargetType(request.getTargetType());
        rule.setTargetUser(primaryUser);
        rule.setTargetUsers(targetUsers);
        rule.setTargetDepartment(primaryDepartment);
        rule.setTargetDepartments(targetDepartments);
        rule.setCourse(course);
        rule.setLeadSource(leadSource);
        rule.setGrade(grade);
        rule.setCourseType(courseType);
        rule.setStream(stream);
    }

    private Specification<LeadAllocationAttemptLog> buildAttemptLogSpecification(
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("attemptTime"), fromDate.atStartOfDay()));
            }
            if (toDate != null) {
                predicates.add(cb.lessThan(root.get("attemptTime"), toDate.plusDays(1).atStartOfDay()));
            }
            if (leadId != null) {
                predicates.add(cb.equal(root.get("leadId"), leadId));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("leadCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("matchingRuleName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("assignedUserName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("failureDetails"), "")), pattern)));
            }
            if (leadSourceId != null) {
                predicates.add(cb.equal(root.get("leadSourceId"), leadSourceId));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("courseId"), courseId));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("targetDepartmentId"), departmentId));
            }
            if (userId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("assignedUserId"), userId),
                        cb.equal(root.get("targetUserId"), userId)));
            }
            if (ruleId != null) {
                predicates.add(cb.equal(root.get("matchingRuleId"), ruleId));
            }
            if (resultStatus != null) {
                predicates.add(cb.equal(root.get("resultStatus"), resultStatus));
            }
            if (failureReason != null) {
                predicates.add(cb.equal(root.get("failureReason"), failureReason));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private AllocationRuleResponse toRuleResponse(LeadAllocationRule rule) {
        Set<User> effectiveUsers = rule.resolveEffectiveTargetUsers();
        List<AllocationRuleResponse.TargetUserSummary> userSummaries = effectiveUsers.stream()
                .map(u -> AllocationRuleResponse.TargetUserSummary.builder()
                        .id(u.getId())
                        .name(formatUserName(u))
                        .username(u.getUsername())
                        .departmentNames(formatUserDepartments(u))
                        .build())
                .toList();
        List<UUID> userIds = userSummaries.stream()
                .map(AllocationRuleResponse.TargetUserSummary::getId)
                .toList();

        Set<Department> effectiveDepts = rule.resolveEffectiveTargetDepartments();
        List<AllocationRuleResponse.TargetDepartmentSummary> deptSummaries = effectiveDepts.stream()
                .map(d -> AllocationRuleResponse.TargetDepartmentSummary.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .code(d.getCode())
                        .build())
                .toList();
        List<UUID> deptIds = deptSummaries.stream()
                .map(AllocationRuleResponse.TargetDepartmentSummary::getId)
                .toList();

        UUID singleUserId = userSummaries.size() == 1 ? userSummaries.get(0).getId() : null;
        String joinedUserNames = userSummaries.isEmpty() ? null
                : userSummaries.stream().map(AllocationRuleResponse.TargetUserSummary::getName).collect(Collectors.joining(", "));
        String singleUsername = userSummaries.size() == 1 ? userSummaries.get(0).getUsername() : null;

        UUID singleDeptId = deptSummaries.size() == 1 ? deptSummaries.get(0).getId() : null;
        String joinedDeptNames = deptSummaries.isEmpty() ? null
                : deptSummaries.stream().map(AllocationRuleResponse.TargetDepartmentSummary::getName).collect(Collectors.joining(", "));

        return AllocationRuleResponse.builder()
                .id(rule.getId())
                .ruleName(rule.getRuleName())
                .description(rule.getDescription())
                .enabled(rule.isEnabled())
                .priority(rule.getPriority())
                .specificityCount(rule.getSpecificityCount())
                .targetType(rule.getTargetType())
                .targetUserId(singleUserId)
                .targetUserName(joinedUserNames)
                .targetUserUsername(singleUsername)
                .targetUserIds(userIds)
                .targetUsers(userSummaries)
                .targetDepartmentId(singleDeptId)
                .targetDepartmentName(joinedDeptNames)
                .targetDepartmentIds(deptIds)
                .targetDepartments(deptSummaries)
                .courseId(extractCourseId(rule))
                .courseName(rule.getCourse() != null ? rule.getCourse().getCourseName() : null)
                .leadSourceId(extractSourceId(rule))
                .leadSourceName(rule.getLeadSource() != null ? rule.getLeadSource().getName() : null)
                .gradeId(extractGradeId(rule))
                .gradeName(rule.getGrade() != null ? rule.getGrade().getName() : null)
                .courseTypeId(extractCourseTypeId(rule))
                .courseTypeName(rule.getCourseType() != null ? rule.getCourseType().getName() : null)
                .streamId(extractStreamId(rule))
                .streamName(rule.getStream() != null ? rule.getStream().getName() : null)
                .createdAt(rule.getCreatedAt())
                .createdBy(rule.getCreatedBy())
                .updatedAt(rule.getUpdatedAt())
                .updatedBy(rule.getUpdatedBy())
                .build();
    }

    private String formatUserDepartments(User user) {
        if (user == null || user.getDepartments() == null || user.getDepartments().isEmpty()) {
            return "";
        }
        return user.getDepartments().stream()
                .filter(d -> d != null && !d.isDeleted() && d.isActive())
                .map(Department::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
    }

    private AllocationAttemptLogResponse toLogResponse(LeadAllocationAttemptLog logEntry) {
        List<ConsideredUserDecisionDTO> users = Collections.emptyList();
        if (logEntry.getConsideredUsersJson() != null && !logEntry.getConsideredUsersJson().isBlank()) {
            try {
                users = OBJECT_MAPPER.readValue(
                        logEntry.getConsideredUsersJson(),
                        new TypeReference<List<ConsideredUserDecisionDTO>>() {});
            } catch (Exception e) {
                log.warn("Failed to deserialize consideredUsersJson for log {}: {}", logEntry.getId(), e.getMessage());
            }
        }
        return AllocationAttemptLogResponse.builder()
                .id(logEntry.getId())
                .leadId(logEntry.getLeadId())
                .leadCode(logEntry.getLeadCode())
                .leadSourceId(logEntry.getLeadSourceId())
                .leadSourceName(logEntry.getLeadSourceName())
                .courseId(logEntry.getCourseId())
                .courseName(logEntry.getCourseName())
                .gradeId(logEntry.getGradeId())
                .gradeName(logEntry.getGradeName())
                .courseTypeId(logEntry.getCourseTypeId())
                .courseTypeName(logEntry.getCourseTypeName())
                .streamId(logEntry.getStreamId())
                .streamName(logEntry.getStreamName())
                .matchingRuleId(logEntry.getMatchingRuleId())
                .matchingRuleName(logEntry.getMatchingRuleName())
                .matchingRulePriority(logEntry.getMatchingRulePriority())
                .targetType(logEntry.getTargetType())
                .targetUserId(logEntry.getTargetUserId())
                .targetUserName(logEntry.getTargetUserName())
                .targetDepartmentId(logEntry.getTargetDepartmentId())
                .targetDepartmentName(logEntry.getTargetDepartmentName())
                .attemptTime(logEntry.getAttemptTime())
                .resultStatus(logEntry.getResultStatus())
                .assignedUserId(logEntry.getAssignedUserId())
                .assignedUserName(logEntry.getAssignedUserName())
                .failureReason(logEntry.getFailureReason())
                .failureDetails(logEntry.getFailureDetails())
                .consideredUsers(users)
                .skippedUsersCount(logEntry.getSkippedUsersCount())
                .initiatingSource(logEntry.getInitiatingSource())
                .initiatingActor(logEntry.getInitiatingActor())
                .build();
    }

    private Course resolveOptionalCourse(UUID id) throws BadRequestException {
        if (id == null) return null;
        return courseRepository.findById(id)
                .filter(c -> !c.isDeleted())
                .orElseThrow(() -> new BadRequestException("Course not found with id: " + id));
    }

    private LeadSource resolveOptionalLeadSource(UUID id) throws BadRequestException {
        if (id == null) return null;
        return leadSourceRepository.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new BadRequestException("Lead source not found with id: " + id));
    }

    private Grade resolveOptionalGrade(UUID id) throws BadRequestException {
        if (id == null) return null;
        return gradeRepository.findById(id)
                .filter(g -> !g.isDeleted())
                .orElseThrow(() -> new BadRequestException("Grade not found with id: " + id));
    }

    private CourseType resolveOptionalCourseType(UUID id) throws BadRequestException {
        if (id == null) return null;
        return courseTypeRepository.findById(id)
                .filter(ct -> !ct.isDeleted())
                .orElseThrow(() -> new BadRequestException("Course type not found with id: " + id));
    }

    private Stream resolveOptionalStream(UUID id) throws BadRequestException {
        if (id == null) return null;
        return streamRepository.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new BadRequestException("Stream not found with id: " + id));
    }

    private boolean isEligibleLeadReceiver(User user) {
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

    private UUID extractCourseId(LeadAllocationRule r) { return r.getCourse() != null ? r.getCourse().getId() : null; }
    private UUID extractSourceId(LeadAllocationRule r) { return r.getLeadSource() != null ? r.getLeadSource().getId() : null; }
    private UUID extractGradeId(LeadAllocationRule r) { return r.getGrade() != null ? r.getGrade().getId() : null; }
    private UUID extractCourseTypeId(LeadAllocationRule r) { return r.getCourseType() != null ? r.getCourseType().getId() : null; }
    private UUID extractStreamId(LeadAllocationRule r) { return r.getStream() != null ? r.getStream().getId() : null; }

    private String formatUserName(User user) {
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return !full.isEmpty() ? full : user.getUsername();
    }

    private String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "SYSTEM";
    }

    private String csvCell(String val) {
        if (val == null) return "";
        String safe = val;
        if (!safe.isEmpty() && (safe.charAt(0) == '=' || safe.charAt(0) == '+' || safe.charAt(0) == '-' || safe.charAt(0) == '@')) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
