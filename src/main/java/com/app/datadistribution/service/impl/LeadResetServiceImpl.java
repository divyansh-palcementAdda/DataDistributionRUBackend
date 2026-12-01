package com.app.datadistribution.service.impl;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.app.datadistribution.dto.lead.BulkLeadResetItemResult;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawRequest;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResetToRawRequest;
import com.app.datadistribution.dto.lead.LeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadResetAuditLog;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.ActivityType;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.enums.ResetHistoryHandling;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.LeadResetAuditLogRepository;
import com.app.datadistribution.repository.LeadStatusHistoryRepository;
import com.app.datadistribution.repository.LeadStatusRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.interfaces.IActivityLogService;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;
import com.app.datadistribution.service.interfaces.ILeadResetService;
import com.app.datadistribution.service.interfaces.ILeadStatusTransitionService;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class LeadResetServiceImpl implements ILeadResetService {

    public static final Set<String> ELIGIBLE_SOURCE_STATUS_CODES = Set.of(
            "NOT_INTERESTED",
            "BAD",
            "FINALLY_NOT_CONNECTED"
    );

    private static final String TARGET_RAW_STATUS_CODE = "RAW";

    private final LeadRepository leadRepository;
    private final LeadStatusRepository leadStatusRepository;
    private final LeadStatusHistoryRepository leadStatusHistoryRepository;
    private final LeadResetAuditLogRepository leadResetAuditLogRepository;
    private final UserRepository userRepository;
    private final ILeadStatusTransitionService leadStatusTransitionService;
    private final ILeadDataScopeService leadDataScopeService;
    private final IActivityLogService activityLogService;
    private final LeadMapper leadMapper;
    private final PlatformTransactionManager transactionManager;

    @Autowired
    public LeadResetServiceImpl(
            LeadRepository leadRepository,
            LeadStatusRepository leadStatusRepository,
            LeadStatusHistoryRepository leadStatusHistoryRepository,
            LeadResetAuditLogRepository leadResetAuditLogRepository,
            UserRepository userRepository,
            ILeadStatusTransitionService leadStatusTransitionService,
            ILeadDataScopeService leadDataScopeService,
            IActivityLogService activityLogService,
            LeadMapper leadMapper,
            @Autowired(required = false) PlatformTransactionManager transactionManager) {
        this.leadRepository = leadRepository;
        this.leadStatusRepository = leadStatusRepository;
        this.leadStatusHistoryRepository = leadStatusHistoryRepository;
        this.leadResetAuditLogRepository = leadResetAuditLogRepository;
        this.userRepository = userRepository;
        this.leadStatusTransitionService = leadStatusTransitionService;
        this.leadDataScopeService = leadDataScopeService;
        this.activityLogService = activityLogService;
        this.leadMapper = leadMapper;
        this.transactionManager = transactionManager;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LeadResetToRawResponse resetLeadToRaw(UUID leadId, LeadResetToRawRequest request)
            throws BadRequestException, UnauthorizedException {

        if (leadId == null) {
            throw new BadRequestException("Lead ID is required");
        }
        if (request == null || request.getHistoryHandling() == null) {
            throw new BadRequestException("History handling option is required (PRESERVE or CLEAR)");
        }

        ResetHistoryHandling historyHandling = request.getHistoryHandling();
        String reason = normalizeReason(request.getReason());

        User currentUser = getCurrentUserEntity();
        enforcePermissions(historyHandling, currentUser);

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        LeadStatus rawStatus = resolveRawTargetStatus();

        LeadResetExecutionOutcome outcome = executeSingleLeadReset(
                leadId, historyHandling, reason, currentUser, dataScope, rawStatus, null, true);

        if ("FAILED".equals(outcome.status) && outcome.notFound) {
            throw new ResourcesNotFoundException(outcome.failureReason);
        }
        if ("FAILED".equals(outcome.status) && outcome.accessDenied) {
            throw new AccessDeniedException(outcome.failureReason);
        }
        if (!"SUCCESS".equals(outcome.status)) {
            throw new BadRequestException(outcome.failureReason);
        }

        if (activityLogService != null) {
            String desc = String.format(
                    "Reset lead %s (%s) from '%s' to '%s' [historyHandling=%s, clearedHistoryCount=%d%s]",
                    outcome.leadCode,
                    outcome.leadId,
                    outcome.previousStatusName,
                    rawStatus.getName(),
                    historyHandling.toAuditLabel(),
                    outcome.clearedHistoryCount,
                    reason != null ? ", reason=" + reason : "");
            activityLogService.logActivity(
                    ActivityType.LEAD_RESET_TO_RAW,
                    "Lead Reset to RAW",
                    desc,
                    currentUser.getUsername());
        }

        return LeadResetToRawResponse.builder()
                .lead(outcome.leadResponse)
                .leadId(outcome.leadId)
                .leadCode(outcome.leadCode)
                .previousStatus(outcome.previousStatusName)
                .previousStatusCode(outcome.previousStatusCode)
                .resultingStatus(rawStatus.getName())
                .resultingStatusCode(TARGET_RAW_STATUS_CODE)
                .historyHandling(historyHandling.toAuditLabel())
                .clearedHistoryCount(outcome.clearedHistoryCount)
                .auditLogId(outcome.auditLogId)
                .resetAt(outcome.resetAt)
                .build();
    }

    @Override
    public BulkLeadResetToRawResponse bulkResetLeadsToRaw(BulkLeadResetToRawRequest request)
            throws BadRequestException, UnauthorizedException {

        if (request == null || request.getLeadIds() == null || request.getLeadIds().isEmpty()) {
            throw new BadRequestException("At least one lead ID is required");
        }
        if (request.getHistoryHandling() == null) {
            throw new BadRequestException("History handling option is required (PRESERVE or CLEAR)");
        }

        ResetHistoryHandling historyHandling = request.getHistoryHandling();
        String reason = normalizeReason(request.getReason());

        User currentUser = getCurrentUserEntity();
        enforcePermissions(historyHandling, currentUser);

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        LeadStatus rawStatus = resolveRawTargetStatus();

        UUID batchId = UUID.randomUUID();
        Set<UUID> seenLeadIds = new HashSet<>();
        List<BulkLeadResetItemResult> results = new ArrayList<>();

        int successfulCount = 0;
        int failedCount = 0;
        int skippedCount = 0;

        for (UUID leadId : request.getLeadIds()) {
            if (leadId == null) {
                failedCount++;
                results.add(BulkLeadResetItemResult.builder()
                        .leadId(null)
                        .outcome("FAILED")
                        .failureReason("Lead ID is null")
                        .build());
                continue;
            }

            if (!seenLeadIds.add(leadId)) {
                skippedCount++;
                results.add(BulkLeadResetItemResult.builder()
                        .leadId(leadId)
                        .outcome("SKIPPED")
                        .failureReason("Duplicate lead ID in batch request")
                        .build());
                continue;
            }

            LeadResetExecutionOutcome outcome = executeInIsolatedTransaction(
                    leadId, historyHandling, reason, currentUser, dataScope, rawStatus, batchId);

            if ("SUCCESS".equals(outcome.status)) {
                successfulCount++;
            } else if ("SKIPPED".equals(outcome.status)) {
                skippedCount++;
            } else {
                failedCount++;
            }

            results.add(BulkLeadResetItemResult.builder()
                    .leadId(leadId)
                    .leadCode(outcome.leadCode)
                    .leadName(outcome.leadName)
                    .outcome(outcome.status)
                    .previousStatus(outcome.previousStatusName)
                    .resultingStatus(outcome.resultingStatusName)
                    .clearedHistoryCount(outcome.clearedHistoryCount)
                    .failureReason(outcome.failureReason)
                    .auditLogId(outcome.auditLogId)
                    .build());
        }

        if (successfulCount > 0 && activityLogService != null) {
            String desc = String.format(
                    "Bulk reset %d/%d lead(s) to RAW (skipped=%d, failed=%d) [historyHandling=%s, batchId=%s%s]",
                    successfulCount,
                    request.getLeadIds().size(),
                    skippedCount,
                    failedCount,
                    historyHandling.toAuditLabel(),
                    batchId,
                    reason != null ? ", reason=" + reason : "");
            activityLogService.logActivity(
                    ActivityType.LEAD_RESET_TO_RAW,
                    "Bulk Lead Reset to RAW",
                    desc,
                    currentUser.getUsername());
        }

        return BulkLeadResetToRawResponse.builder()
                .batchId(batchId)
                .totalRequested(request.getLeadIds().size())
                .successfulCount(successfulCount)
                .failedCount(failedCount)
                .skippedCount(skippedCount)
                .historyHandling(historyHandling.toAuditLabel())
                .results(results)
                .build();
    }

    private LeadResetExecutionOutcome executeInIsolatedTransaction(
            UUID leadId,
            ResetHistoryHandling historyHandling,
            String reason,
            User currentUser,
            UserDataScope dataScope,
            LeadStatus rawStatus,
            UUID batchId) {

        if (transactionManager == null) {
            try {
                return executeSingleLeadReset(leadId, historyHandling, reason, currentUser, dataScope, rawStatus, batchId, false);
            } catch (Exception ex) {
                log.error("Bulk reset failed for lead {}: {}", leadId, ex.getMessage(), ex);
                return LeadResetExecutionOutcome.failed(leadId, null, null, null, ex.getMessage());
            }
        }

        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return template.execute(status -> {
                LeadResetExecutionOutcome outcome = executeSingleLeadReset(
                        leadId, historyHandling, reason, currentUser, dataScope, rawStatus, batchId, false);
                if (!"SUCCESS".equals(outcome.status)) {
                    status.setRollbackOnly();
                }
                return outcome;
            });
        } catch (Exception ex) {
            log.error("Bulk reset transaction failed for lead {}: {}", leadId, ex.getMessage(), ex);
            return LeadResetExecutionOutcome.failed(leadId, null, null, null, ex.getMessage());
        }
    }

    private LeadResetExecutionOutcome executeSingleLeadReset(
            UUID leadId,
            ResetHistoryHandling historyHandling,
            String reason,
            User currentUser,
            UserDataScope dataScope,
            LeadStatus rawStatus,
            UUID batchId,
            boolean mapLeadResponse) {

        Optional<Lead> lockedLeadOpt = leadRepository.findByIdForUpdate(leadId);
        if (lockedLeadOpt.isEmpty() || lockedLeadOpt.get().isDeleted()) {
            return LeadResetExecutionOutcome.notFound(leadId, "Lead not found or deleted with id: " + leadId);
        }

        Lead lead = lockedLeadOpt.get();
        String leadCode = lead.getLeadCode();
        String leadName = lead.getFullName();

        try {
            leadDataScopeService.validateLeadWriteAccess(lead, dataScope);
        } catch (UnauthorizedException | AccessDeniedException | BadRequestException ex) {
            return LeadResetExecutionOutcome.accessDenied(leadId, leadCode, leadName,
                    lead.getCurrentStatus() != null ? lead.getCurrentStatus().getName() : null,
                    ex.getMessage());
        }

        LeadStatus previousStatus = lead.getCurrentStatus();
        String prevName = previousStatus != null ? previousStatus.getName() : null;
        String prevCode = resolveNormalizedStatusCode(previousStatus);

        if (!isEligibleSourceStatus(previousStatus)) {
            String msg = String.format(
                    "Lead status '%s' is not eligible for Reset to RAW. Only NOT_INTERESTED, BAD, and FINALLY_NOT_CONNECTED leads can be reset.",
                    prevName != null ? prevName : "Unknown");
            return LeadResetExecutionOutcome.skipped(leadId, leadCode, leadName, prevName, msg);
        }

        LocalDateTime now = LocalDateTime.now();
        int clearedCount = 0;
        Lead savedLead;

        if (historyHandling == ResetHistoryHandling.PRESERVE) {
            String feedback = (reason != null && !reason.isBlank())
                    ? reason
                    : "Lead reset to " + rawStatus.getName() + " by admin (History Preserved)";
            try {
                savedLead = leadStatusTransitionService.executeStatusTransition(lead, rawStatus, currentUser, feedback);
            } catch (BadRequestException ex) {
                return LeadResetExecutionOutcome.failed(leadId, leadCode, leadName, prevName, ex.getMessage());
            }
        } else {
            // CLEAR mode: remove only status-history rows for this lead, preserving all other lead relations
            clearedCount = leadStatusHistoryRepository.deleteByLeadId(lead.getId());
            if (lead.getStatusHistories() != null) {
                lead.getStatusHistories().clear();
            }
            lead.setCurrentStatus(rawStatus);
            lead.setLastContactedAt(now);
            savedLead = leadRepository.save(lead);
        }

        LeadResetAuditLog auditLog = LeadResetAuditLog.builder()
                .leadId(savedLead.getId())
                .leadCode(savedLead.getLeadCode())
                .previousStatusId(previousStatus != null ? previousStatus.getId() : null)
                .previousStatusCode(prevCode)
                .previousStatusName(prevName)
                .newStatusId(rawStatus.getId())
                .newStatusCode(TARGET_RAW_STATUS_CODE)
                .newStatusName(rawStatus.getName())
                .actingAdminId(currentUser.getId())
                .actingAdminUsername(currentUser.getUsername())
                .operationType("RESET_TO_RAW")
                .historyHandling(historyHandling.toAuditLabel())
                .clearedHistoryCount(clearedCount)
                .reason(reason)
                .batchId(batchId)
                .createdAt(now)
                .build();

        LeadResetAuditLog savedAudit = leadResetAuditLogRepository.save(auditLog);

        log.info("Lead reset to RAW: lead={} ({}), {} -> {}, historyHandling={}, clearedRows={}, admin={}, auditId={}",
                savedLead.getLeadCode(), savedLead.getId(), prevCode, TARGET_RAW_STATUS_CODE,
                historyHandling.toAuditLabel(), clearedCount, currentUser.getUsername(),
                savedAudit != null ? savedAudit.getId() : null);

        LeadResponse dto = mapLeadResponse ? leadMapper.toDto(savedLead) : null;

        return LeadResetExecutionOutcome.builder()
                .status("SUCCESS")
                .leadId(savedLead.getId())
                .leadCode(savedLead.getLeadCode())
                .leadName(savedLead.getFullName())
                .previousStatusName(prevName)
                .previousStatusCode(prevCode)
                .resultingStatusName(rawStatus.getName())
                .clearedHistoryCount(clearedCount)
                .auditLogId(savedAudit != null ? savedAudit.getId() : null)
                .resetAt(now)
                .leadResponse(dto)
                .build();
    }

    private LeadStatus resolveRawTargetStatus() throws BadRequestException {
        LeadStatus rawStatus = leadStatusRepository.findByCodeIgnoreCase(TARGET_RAW_STATUS_CODE)
                .orElseThrow(() -> new ResourcesNotFoundException("Target RAW status not found in system"));
        if (rawStatus.isDeleted() || !rawStatus.isActive()) {
            throw new BadRequestException("Target RAW status is inactive or deleted");
        }
        return rawStatus;
    }

    public static boolean isEligibleSourceStatus(LeadStatus status) {
        if (status == null || status.isDeleted()) {
            return false;
        }
        String normalizedCode = resolveNormalizedStatusCode(status);
        return normalizedCode != null && ELIGIBLE_SOURCE_STATUS_CODES.contains(normalizedCode);
    }

    public static String resolveNormalizedStatusCode(LeadStatus status) {
        if (status == null) {
            return null;
        }
        if (status.getCode() != null && !status.getCode().isBlank()) {
            return status.getCode().trim().toUpperCase(Locale.ROOT);
        }
        if (status.getName() != null && !status.getName().isBlank()) {
            return status.getName().trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        }
        return null;
    }

    private void enforcePermissions(ResetHistoryHandling historyHandling, User currentUser) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (!hasPermission(auth, currentUser, PermissionType.LEAD_RESET_TO_RAW.name())) {
            throw new AccessDeniedException("Missing required permission: " + PermissionType.LEAD_RESET_TO_RAW.name());
        }

        if (historyHandling == ResetHistoryHandling.CLEAR
                && !hasPermission(auth, currentUser, PermissionType.LEAD_STATUS_HISTORY_CLEAR.name())) {
            throw new AccessDeniedException("Missing required permission to clear status history: "
                    + PermissionType.LEAD_STATUS_HISTORY_CLEAR.name());
        }
    }

    private boolean hasPermission(Authentication auth, User currentUser, String permissionName) {
        boolean hasFineGrainedAuthorities = false;
        if (auth != null && auth.getAuthorities() != null) {
            for (GrantedAuthority ga : auth.getAuthorities()) {
                String authority = ga.getAuthority();
                if (authority != null && !authority.startsWith("ROLE_")) {
                    hasFineGrainedAuthorities = true;
                    if (permissionName.equalsIgnoreCase(authority)) {
                        return true;
                    }
                }
            }
        }
        if (hasFineGrainedAuthorities) {
            return false;
        }

        // Fallback to active roles' active permissions (never checking role names)
        if (currentUser != null && currentUser.getRoles() != null) {
            for (Role role : currentUser.getRoles()) {
                if (role != null && role.isActive() && !role.isDeleted() && role.getPermissions() != null) {
                    for (Permission p : role.getPermissions()) {
                        if (p != null && p.isActive() && !p.isDeleted()
                                && (permissionName.equalsIgnoreCase(p.getName())
                                    || permissionName.equalsIgnoreCase(p.getCode()))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private User getCurrentUserEntity() throws UnauthorizedException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new UnauthorizedException("User is not authenticated");
        }
        String username = auth.getName();
        return userRepository.findByUsername(username)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("User not found with username: " + username));
    }

    private String normalizeReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        String trimmed = reason.trim();
        return trimmed.length() > 500 ? trimmed.substring(0, 500) : trimmed;
    }

    @lombok.Builder
    private static class LeadResetExecutionOutcome {
        private final String status; // SUCCESS, SKIPPED, FAILED
        private final UUID leadId;
        private final String leadCode;
        private final String leadName;
        private final String previousStatusName;
        private final String previousStatusCode;
        private final String resultingStatusName;
        private final int clearedHistoryCount;
        private final String failureReason;
        private final UUID auditLogId;
        private final LocalDateTime resetAt;
        private final LeadResponse leadResponse;
        private final boolean notFound;
        private final boolean accessDenied;

        static LeadResetExecutionOutcome notFound(UUID leadId, String reason) {
            return LeadResetExecutionOutcome.builder()
                    .status("FAILED")
                    .leadId(leadId)
                    .failureReason(reason)
                    .notFound(true)
                    .build();
        }

        static LeadResetExecutionOutcome accessDenied(UUID leadId, String code, String name, String prevName, String reason) {
            return LeadResetExecutionOutcome.builder()
                    .status("FAILED")
                    .leadId(leadId)
                    .leadCode(code)
                    .leadName(name)
                    .previousStatusName(prevName)
                    .resultingStatusName(prevName)
                    .failureReason(reason)
                    .accessDenied(true)
                    .build();
        }

        static LeadResetExecutionOutcome skipped(UUID leadId, String code, String name, String prevName, String reason) {
            return LeadResetExecutionOutcome.builder()
                    .status("SKIPPED")
                    .leadId(leadId)
                    .leadCode(code)
                    .leadName(name)
                    .previousStatusName(prevName)
                    .resultingStatusName(prevName)
                    .failureReason(reason)
                    .build();
        }

        static LeadResetExecutionOutcome failed(UUID leadId, String code, String name, String prevName, String reason) {
            return LeadResetExecutionOutcome.builder()
                    .status("FAILED")
                    .leadId(leadId)
                    .leadCode(code)
                    .leadName(name)
                    .previousStatusName(prevName)
                    .resultingStatusName(prevName)
                    .failureReason(reason)
                    .build();
        }
    }
}
