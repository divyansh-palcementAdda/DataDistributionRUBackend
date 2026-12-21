package com.app.datadistribution.service.impl;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.dto.lead.DuplicateAllocationResult;
import com.app.datadistribution.dto.lead.LeadAssignmentHistoryResponse;
import com.app.datadistribution.dto.lead.LeadAssignmentRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadAssignmentHistory;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.event.LeadAllocatedEvent;
import com.app.datadistribution.event.LeadReassignedEvent;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.LeadAssignmentHistoryRepository;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.interfaces.ILeadActionEnforcementService;
import com.app.datadistribution.service.interfaces.ILeadAssignmentService;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;
import com.app.datadistribution.service.util.LeadDepartmentResolver;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeadAssignmentServiceImpl implements ILeadAssignmentService {

    public static final String DUPLICATE_AUTO_ALLOCATION_REASON = "DUPLICATE_LEAD_CREATION_AUTO_ALLOCATION";

    private final LeadAssignmentHistoryRepository leadAssignmentHistoryRepository;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final LeadMapper leadMapper;
    private final ILeadDataScopeService leadDataScopeService;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private ILeadActionEnforcementService leadActionEnforcementService;

    public void setLeadActionEnforcementService(ILeadActionEnforcementService leadActionEnforcementService) {
        this.leadActionEnforcementService = leadActionEnforcementService;
    }

    @Override
    @Transactional
    public LeadResponse assignLead(UUID leadId, LeadAssignmentRequest request)
            throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        User currentUser = getCurrentUserEntity();
        User oldAssignedUser = lead.getAssignedTo();
        User newAssignedUser = userRepository.findById(request.getAssignedToUserId())
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException(
                        "User to assign not found with id: " + request.getAssignedToUserId()));

        if (dataScope.isSelfScope() && !newAssignedUser.getId().equals(dataScope.getUserId())) {
            throw new BadRequestException("Counselors can only assign leads to themselves.");
        }
        if (dataScope.isDepartmentScope() && dataScope.getDepartmentUserIds() != null
                && !dataScope.getDepartmentUserIds().contains(newAssignedUser.getId())) {
            throw new BadRequestException("HOD can only assign leads to users in their mapped department(s).");
        }

        if (oldAssignedUser != null && oldAssignedUser.getId().equals(newAssignedUser.getId())) {
            return leadMapper.toDto(lead);
        }

        // Update Lead assignment & synchronize Department with new assignee
        lead.setAssignedTo(newAssignedUser);
        lead.setDepartment(LeadDepartmentResolver.resolveDepartmentForUser(newAssignedUser, lead.getDepartment()));
        Lead savedLead = leadRepository.save(lead);

        // Save Assignment History trail
        LeadAssignmentHistory history = LeadAssignmentHistory.builder()
                .lead(savedLead)
                .oldAssignedUser(oldAssignedUser)
                .newAssignedUser(newAssignedUser)
                .changedByUser(currentUser)
                .remarks(request.getRemarks())
                .build();
        leadAssignmentHistoryRepository.save(history);

        log.info("Lead {} reassigned: {} -> {}", lead.getLeadCode(),
                oldAssignedUser != null ? oldAssignedUser.getUsername() : "NONE",
                newAssignedUser.getUsername());

        // Publish event for transaction-safe email & in-app notifications
        if (eventPublisher != null) {
            String deptName = (savedLead.getDepartment() != null) ? savedLead.getDepartment().getName()
                    : "General Department";
            if (oldAssignedUser != null) {
                String sourceName = (oldAssignedUser.getFirstName() != null ? oldAssignedUser.getFirstName() : "")
                        + " " + (oldAssignedUser.getLastName() != null ? oldAssignedUser.getLastName() : "");
                eventPublisher.publishEvent(LeadReassignedEvent.builder()
                        .targetUserId(newAssignedUser.getId())
                        .sourceUserId(oldAssignedUser.getId())
                        .sourceUserName(sourceName.trim())
                        .reassignedByUserId(currentUser != null ? currentUser.getId() : null)
                        .reassignedCount(1)
                        .departmentName(deptName)
                        .reason(request.getRemarks())
                        .reassignmentTime(LocalDateTime.now())
                        .batchId(UUID.randomUUID().toString())
                        .build());
            } else {
                eventPublisher.publishEvent(LeadAllocatedEvent.builder()
                        .targetUserId(newAssignedUser.getId())
                        .allocatedByUserId(currentUser != null ? currentUser.getId() : null)
                        .allocatedCount(1)
                        .departmentName(deptName)
                        .allocationTime(LocalDateTime.now())
                        .batchId(UUID.randomUUID().toString())
                        .build());
            }
        }

        return leadMapper.toDto(savedLead);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadAssignmentHistoryResponse> getAssignmentHistoryByLeadId(UUID leadId) throws UnauthorizedException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        try {
            UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
            leadDataScopeService.validateLeadReadAccess(lead, dataScope);
        } catch (BadRequestException e) {
            throw new UnauthorizedException("Cannot resolve user data scope: " + e.getMessage());
        }

        return leadAssignmentHistoryRepository.findByLeadIdOrderByCreatedAtDesc(leadId).stream()
                .map(leadMapper::toDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public DuplicateAllocationResult allocateDuplicateLeadToCreator(UUID leadId, User creator, String reason)
            throws BadRequestException, UnauthorizedException {
        if (leadId == null) {
            throw new BadRequestException("Lead ID is required for duplicate auto-allocation");
        }
        if (creator == null || creator.getId() == null || creator.isDeleted() || !creator.isActive()) {
            return DuplicateAllocationResult.builder()
                    .allocated(false)
                    .reason("No active authenticated user available as allocation target")
                    .build();
        }

        // Acquire row-level pessimistic write lock to prevent concurrent double allocation
        Lead lead = leadRepository.findByIdForUpdate(leadId)
                .or(() -> leadRepository.findById(leadId).filter(l -> !l.isDeleted()))
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        if (lead.getAssignedTo() != null) {
            log.info("Duplicate auto-allocation skipped for lead {}: already allocated to user {}",
                    lead.getLeadCode(), lead.getAssignedTo().getUsername());
            return DuplicateAllocationResult.builder()
                    .allocated(false)
                    .lead(lead)
                    .reason("Existing lead is already allocated")
                    .build();
        }

        LeadStatus currentStatus = lead.getCurrentStatus();
        boolean statusEligible = isEligibleDuplicateStatus(currentStatus);
        if (!statusEligible) {
            String statusCode = currentStatus != null ? currentStatus.getCode() : "NONE";
            log.info("Duplicate auto-allocation skipped for lead {}: status '{}' is not eligible",
                    lead.getLeadCode(), statusCode);
            return DuplicateAllocationResult.builder()
                    .allocated(false)
                    .lead(lead)
                    .reason("Existing lead status '" + statusCode + "' is not eligible for duplicate auto-allocation")
                    .build();
        }

        String effectiveReason = (reason != null && !reason.isBlank()) ? reason : DUPLICATE_AUTO_ALLOCATION_REASON;

        lead.setAssignedTo(creator);
        lead.setDepartment(LeadDepartmentResolver.resolveDepartmentForUser(creator, lead.getDepartment()));
        Lead savedLead = leadRepository.save(lead);

        LeadAssignmentHistory history = LeadAssignmentHistory.builder()
                .lead(savedLead)
                .oldAssignedUser(null)
                .newAssignedUser(creator)
                .changedByUser(creator)
                .remarks(effectiveReason)
                .build();
        LeadAssignmentHistory savedHistory = leadAssignmentHistoryRepository.save(history);
        if (savedLead.getAssignmentHistories() != null) {
            savedLead.getAssignmentHistories().add(savedHistory);
        }

        log.info("Duplicate lead {} auto-allocated to authenticated creator {} (status={}, reason={})",
                savedLead.getLeadCode(), creator.getUsername(),
                currentStatus != null ? currentStatus.getCode() : "NONE", effectiveReason);

        if (eventPublisher != null) {
            String deptName = savedLead.getDepartment() != null ? savedLead.getDepartment().getName()
                    : "General Department";
            eventPublisher.publishEvent(LeadAllocatedEvent.builder()
                    .targetUserId(creator.getId())
                    .allocatedByUserId(creator.getId())
                    .allocatedCount(1)
                    .departmentName(deptName)
                    .allocationTime(LocalDateTime.now())
                    .batchId(UUID.randomUUID().toString())
                    .build());
        }

        return DuplicateAllocationResult.builder()
                .allocated(true)
                .lead(savedLead)
                .reason(effectiveReason)
                .build();
    }

    private boolean isEligibleDuplicateStatus(LeadStatus status) {
        if (status == null) {
            return false;
        }
        if (leadActionEnforcementService != null) {
            return leadActionEnforcementService.isDuplicateAutoAllocationEligibleStatus(status);
        }
        // Fallback status classification when enforcement bean is omitted in isolated tests
        Set<LeadStatus> visited = new HashSet<>();
        LeadStatus current = status;
        while (current != null && !visited.contains(current)) {
            visited.add(current);
            String code = current.getCode() != null ? current.getCode().trim().toUpperCase(Locale.ROOT) : "";
            String name = current.getName() != null ? current.getName().trim().toUpperCase(Locale.ROOT) : "";
            if ("RAW".equals(code) || "RAW".equals(name)
                    || "BAD".equals(code) || "BAD".equals(name)
                    || "NOT_INTERESTED".equals(code) || "NOT INTERESTED".equals(name)
                    || code.contains("NOT_INTERESTED") || name.contains("NOT INTERESTED")
                    || code.equals("NOT_CONNECTED") || name.equals("NOT CONNECTED")
                    || code.startsWith("NOT_CONNECTED") || name.startsWith("NOT CONNECTED")
                    || code.contains("FINALLY_NOT_CONNECTED") || name.contains("FINALLY NOT CONNECTED")
                    || code.contains("CALL_NOT_CONNECTED") || name.contains("CALL NOT CONNECTED")
                    || code.contains("NOT_REACHABLE") || name.contains("NOT REACHABLE")
                    || code.contains("SWITCHED_OFF") || name.contains("SWITCHED OFF")
                    || code.contains("BUSY") || name.contains("BUSY")) {
                return true;
            }
            current = current.getParentStatus();
        }
        return false;
    }

    private User getCurrentUserEntity() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication
                .getPrincipal() instanceof com.app.datadistribution.security.UserDetailsImpl userDetails) {
            return userRepository.findById(userDetails.getId()).orElse(null);
        }
        return null;
    }
}
