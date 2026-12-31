package com.app.datadistribution.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.datacenter.DataCenterTransferHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterTransferRequest;
import com.app.datadistribution.dto.datacenter.DataCenterTransferResponse;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.DataCenterTransferHistory;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.DataCenterAuditActionType;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.DataCenterRecordRepository;
import com.app.datadistribution.repository.DataCenterTransferHistoryRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.service.interfaces.ILeadService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterTransferServiceImpl {

    private final DataCenterRecordRepository recordRepository;
    private final DataCenterTransferHistoryRepository transferHistoryRepository;
    private final LeadSourceRepository leadSourceRepository;
    private final DataCenterAccessService accessService;
    private final DataCenterRecordServiceImpl recordService;
    private final ILeadService leadService;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    public void setTransactionManager(PlatformTransactionManager transactionManager) {
        this.transactionManager = transactionManager;
    }

    @Transactional
    public DataCenterTransferResponse transferToLeads(UUID recordId, DataCenterTransferRequest request)
            throws BadRequestException, UnauthorizedException {
        User actor = accessService.getCurrentUser();
        accessService.requirePermission(PermissionType.DATA_CENTER_TRANSFER_TO_LEADS);

        DataCenterRecord record = recordRepository.findByIdForUpdate(recordId)
                .or(() -> recordRepository.findByIdAndIsDeletedFalse(recordId))
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + recordId));

        UUID effectiveSourceId = request != null && request.getLeadSourceId() != null
                ? request.getLeadSourceId()
                : (record.getSource() != null ? record.getSource().getId() : null);
        if (effectiveSourceId == null) {
            throw new BadRequestException("Lead Source must be selected at transfer time.");
        }

        // Idempotency guard: repeated clicks return existing transfer metadata without creating duplicate leads
        if (record.isTransferredToLead() && record.getTransferredLeadId() != null) {
            return DataCenterTransferResponse.builder()
                    .recordId(record.getId())
                    .recordCode(record.getRecordCode())
                    .transferred(true)
                    .duplicateLeadMatched(false)
                    .transferStatus("ALREADY_TRANSFERRED")
                    .leadId(record.getTransferredLeadId())
                    .leadCode(record.getTransferredLeadCode())
                    .transferredAt(record.getTransferredAt())
                    .message("Record was already transferred to Lead " + record.getTransferredLeadCode() + ".")
                    .build();
        }

        if (record.getCurrentStage() != DataCenterStage.COMMUNITY
                || record.getValidationStatus() != DataCenterValidationStatus.VALIDATED) {
            throw new BadRequestException("Only validated Community-stage records can be transferred to Leads CRM.");
        }
        if (record.getFullName() == null || record.getFullName().isBlank()) {
            throw new BadRequestException("Student full name is required before transferring to Leads CRM.");
        }

        LeadSource leadSource = leadSourceRepository.findById(effectiveSourceId)
                .filter(s -> !s.isDeleted() && s.isActive())
                .orElseThrow(() -> new BadRequestException("Active Lead Source not found with id: " + effectiveSourceId));

        LeadRequest leadRequest = buildCanonicalLeadRequest(record, leadSource,
                request != null ? request : DataCenterTransferRequest.builder().leadSourceId(effectiveSourceId).build());

        LeadResponse leadResult;
        try {
            leadResult = leadService.create(leadRequest);
        } catch (Exception ex) {
            recordFailureSafely(record.getId(), leadSource.getId(), leadSource.getName(), ex.getMessage(), actor);
            if (ex instanceof BadRequestException badEx) {
                throw badEx;
            }
            if (ex instanceof UnauthorizedException unauthEx) {
                throw unauthEx;
            }
            throw new BadRequestException("Lead transfer failed cleanly (Data Center record preserved): " + ex.getMessage());
        }

        boolean dupMatched = Boolean.TRUE.equals(leadResult.getIsExistingLeadMatched())
                || "MATCHED".equalsIgnoreCase(leadResult.getCreationOutcome());
        String status = dupMatched ? "DUPLICATE_MATCHED" : "SUCCESS";
        LocalDateTime now = LocalDateTime.now();

        DataCenterCommunityStatus prevComStatus = record.getCommunityStatus();
        record.setTransferredToLead(true);
        record.setTransferredLeadId(leadResult.getId());
        record.setTransferredLeadCode(leadResult.getLeadCode());
        record.setTransferredAt(now);
        record.setTransferredByUser(actor);
        record.setCommunityStatus(DataCenterCommunityStatus.TRANSFERRED);
        record.setUpdatedBy(actor.getUsername());
        recordRepository.saveAndFlush(record);

        String details = dupMatched
                ? "Matched and enriched existing Lead " + leadResult.getLeadCode() + " with source '" + leadSource.getName() + "'"
                : "Created new RAW Lead " + leadResult.getLeadCode() + " with source '" + leadSource.getName() + "'";

        transferHistoryRepository.save(DataCenterTransferHistory.builder()
                .record(record)
                .leadSource(leadSource)
                .leadSourceName(leadSource.getName())
                .transferStatus(status)
                .targetLeadId(leadResult.getId())
                .targetLeadCode(leadResult.getLeadCode())
                .outcomeDetails(details)
                .initiatedByUser(actor)
                .initiatedByUsername(actor.getUsername())
                .attemptedAt(now)
                .build());

        recordService.recordStageHistory(record, DataCenterStage.COMMUNITY, DataCenterStage.COMMUNITY,
                record.getValidationStatus(), record.getValidationStatus(),
                prevComStatus, DataCenterCommunityStatus.TRANSFERRED,
                "Transferred to Leads CRM", details, actor);
        recordService.recordAudit(record,
                dupMatched ? DataCenterAuditActionType.TRANSFER_DUPLICATE_MATCHED : DataCenterAuditActionType.TRANSFER_SUCCESS,
                actor, null, details);

        return DataCenterTransferResponse.builder()
                .recordId(record.getId())
                .recordCode(record.getRecordCode())
                .transferred(true)
                .duplicateLeadMatched(dupMatched)
                .transferStatus(status)
                .leadId(leadResult.getId())
                .leadCode(leadResult.getLeadCode())
                .leadSourceName(leadSource.getName())
                .transferredAt(now)
                .message(details)
                .build();
    }

    @Transactional(readOnly = true)
    public List<DataCenterTransferHistoryResponse> getTransferHistoryForRecord(UUID recordId)
            throws UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_TRANSFER_TO_LEADS,
                PermissionType.DATA_CENTER_VIEW_AUDIT,
                PermissionType.DATA_CENTER_VIEW_COMMUNITY,
                PermissionType.DATA_CENTER_VIEW_ALL);
        return transferHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByAttemptedAtDesc(recordId).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterTransferHistoryResponse> getAllTransferHistory(int page, int size)
            throws UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_TRANSFER_TO_LEADS,
                PermissionType.DATA_CENTER_VIEW_AUDIT,
                PermissionType.DATA_CENTER_VIEW_ALL);
        Page<DataCenterTransferHistory> p = transferHistoryRepository.findByIsDeletedFalseOrderByAttemptedAtDesc(
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return PageResponseDTO.of(p.getContent().stream().map(this::toHistoryResponse).toList(), p);
    }

    private LeadRequest buildCanonicalLeadRequest(
            DataCenterRecord record,
            LeadSource leadSource,
            DataCenterTransferRequest req) {

        List<UUID> interestedIds = record.getInterestedCourses() != null
                ? record.getInterestedCourses().stream().map(Course::getId).toList()
                : null;
        List<UUID> programIds = record.getPrograms() != null && !record.getPrograms().isEmpty()
                ? record.getPrograms().stream().map(Program::getId).toList()
                : (record.getProgram() != null ? List.of(record.getProgram().getId()) : null);

        StringBuilder remarksBuilder = new StringBuilder();
        remarksBuilder.append("[Data Center Transfer: ").append(record.getRecordCode()).append("]");
        if (record.getCommunityRemarks() != null && !record.getCommunityRemarks().isBlank()) {
            remarksBuilder.append(" | Community: ").append(record.getCommunityRemarks());
        }
        if (record.getValidationRemarks() != null && !record.getValidationRemarks().isBlank()) {
            remarksBuilder.append(" | Validation: ").append(record.getValidationRemarks());
        }
        if (record.getSchool() != null && !record.getSchool().isBlank()) {
            remarksBuilder.append(" | School: ").append(record.getSchool().trim());
        }
        if (req != null && req.getRemarks() != null && !req.getRemarks().isBlank()) {
            remarksBuilder.append(" | Transfer Note: ").append(req.getRemarks().trim());
        }

        String sourceDetails = req.getSourceDetails() != null && !req.getSourceDetails().isBlank()
                ? req.getSourceDetails().trim()
                : ("Data Center Transfer (" + record.getRecordCode()
                        + (record.getCollectionSource() != null ? " • " + record.getCollectionSource() : "") + ")");
        if (sourceDetails.length() > 255) {
            sourceDetails = sourceDetails.substring(0, 255);
        }

        return LeadRequest.builder()
                .fullName(record.getFullName())
                .phoneNumber(record.getStudentPhone())
                .alternatePhoneNumber(record.getAlternatePhoneNumber())
                .email(record.getEmail())
                .city(record.getCity())
                .state(record.getState())
                .country(record.getCountry())
                .preferredStudyState(record.getPreferredStudyState())
                .preferredStudyCity(record.getPreferredStudyCity())
                .leadSourceIds(List.of(leadSource.getId()))
                .sourceDetails(sourceDetails)
                .gradeId(record.getGrade() != null ? record.getGrade().getId() : null)
                .boardId(record.getBoard() != null ? record.getBoard().getId() : null)
                .streamId(record.getStream() != null ? record.getStream().getId() : null)
                .courseTypeId(record.getCourseType() != null ? record.getCourseType().getId() : null)
                .courseId(record.getCourse() != null ? record.getCourse().getId() : null)
                .interestedCourseIds(interestedIds)
                .programIds(programIds)
                .remarks(remarksBuilder.toString())
                .assignedToUserId(null) // Unallocated RAW lead per canonical Lead rules / Auto-Allocation Engine
                .statusId(null)         // Defaults to canonical RAW status
                .active(true)
                .build();
    }

    private void recordFailureSafely(UUID recordId, UUID leadSourceId, String leadSourceName, String errorMsg, User actor) {
        Runnable action = () -> {
            DataCenterRecord rec = recordRepository.findByIdAndIsDeletedFalse(recordId).orElse(null);
            LeadSource src = leadSourceRepository.findById(leadSourceId).orElse(null);
            if (rec == null) return;
            transferHistoryRepository.save(DataCenterTransferHistory.builder()
                    .record(rec)
                    .leadSource(src)
                    .leadSourceName(leadSourceName)
                    .transferStatus("FAILED")
                    .outcomeDetails("Lead transfer failed; Data Center record preserved for safe retry.")
                    .errorMessage(errorMsg)
                    .initiatedByUser(actor)
                    .initiatedByUsername(actor != null ? actor.getUsername() : "SYSTEM")
                    .attemptedAt(LocalDateTime.now())
                    .build());
            recordService.recordAudit(rec, DataCenterAuditActionType.TRANSFER_FAILED, actor, null,
                    "Lead transfer failed: " + errorMsg);
        };

        try {
            if (transactionManager != null) {
                TransactionTemplate tmpl = new TransactionTemplate(transactionManager);
                tmpl.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                tmpl.executeWithoutResult(status -> action.run());
            } else {
                action.run();
            }
        } catch (Exception logEx) {
            log.warn("Could not persist transfer failure audit log for record {}: {}", recordId, logEx.getMessage());
        }
    }

    private DataCenterTransferHistoryResponse toHistoryResponse(DataCenterTransferHistory h) {
        return DataCenterTransferHistoryResponse.builder()
                .id(h.getId())
                .recordId(h.getRecord() != null ? h.getRecord().getId() : null)
                .recordCode(h.getRecord() != null ? h.getRecord().getRecordCode() : null)
                .leadSourceId(h.getLeadSource() != null ? h.getLeadSource().getId() : null)
                .leadSourceName(h.getLeadSourceName())
                .transferStatus(h.getTransferStatus())
                .targetLeadId(h.getTargetLeadId())
                .targetLeadCode(h.getTargetLeadCode())
                .outcomeDetails(h.getOutcomeDetails())
                .errorMessage(h.getErrorMessage())
                .initiatedByUsername(h.getInitiatedByUsername())
                .attemptedAt(h.getAttemptedAt())
                .build();
    }
}
