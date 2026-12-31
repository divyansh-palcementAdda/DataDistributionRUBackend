package com.app.datadistribution.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.datacenter.DataCenterAssignmentRequest;
import com.app.datadistribution.dto.datacenter.DataCenterAuditHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterCommunityCompletionRequest;
import com.app.datadistribution.dto.datacenter.DataCenterDashboardStatsResponse;
import com.app.datadistribution.dto.datacenter.DataCenterRecordRequest;
import com.app.datadistribution.dto.datacenter.DataCenterRecordResponse;
import com.app.datadistribution.dto.datacenter.DataCenterStageFieldConfigDTO;
import com.app.datadistribution.dto.datacenter.DataCenterStageHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterValidationDecisionRequest;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.DataCenterAuditHistory;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.DataCenterRecordAssignment;
import com.app.datadistribution.entity.DataCenterStageFieldConfig;
import com.app.datadistribution.entity.DataCenterStageHistory;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.DataCenterAuditActionType;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterPhoneOwnership;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.BoardRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseTypeRepository;
import com.app.datadistribution.repository.DataCenterAuditHistoryRepository;
import com.app.datadistribution.repository.DataCenterRecordAssignmentRepository;
import com.app.datadistribution.repository.DataCenterRecordRepository;
import com.app.datadistribution.repository.DataCenterStageFieldConfigRepository;
import com.app.datadistribution.repository.DataCenterStageHistoryRepository;
import com.app.datadistribution.repository.GradeRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.repository.StreamRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.interfaces.ILeadDeduplicationService;
import com.app.datadistribution.service.interfaces.ILocationService;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterRecordServiceImpl {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "createdAt", "updatedAt", "fullName", "studentPhone", "city", "state",
            "currentStage", "validationStatus", "communityStatus", "recordCode");

    private final DataCenterRecordRepository recordRepository;
    private final DataCenterStageHistoryRepository stageHistoryRepository;
    private final DataCenterAuditHistoryRepository auditHistoryRepository;
    private final DataCenterRecordAssignmentRepository assignmentRepository;
    private final DataCenterStageFieldConfigRepository stageFieldConfigRepository;
    private final DataCenterAccessService accessService;
    private final DataCenterFieldSecurityService fieldSecurityService;
    private final ILeadDeduplicationService deduplicationService;
    private final ILocationService locationService;
    private final GradeRepository gradeRepository;
    private final BoardRepository boardRepository;
    private final StreamRepository streamRepository;
    private final CourseTypeRepository courseTypeRepository;
    private final CourseRepository courseRepository;
    private final ProgramRepository programRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private LeadSourceRepository leadSourceRepository;

    @Autowired(required = false)
    private DataCenterDistributionService distributionService;

    public void setLeadSourceRepository(LeadSourceRepository leadSourceRepository) {
        this.leadSourceRepository = leadSourceRepository;
    }

    public void setDistributionService(DataCenterDistributionService distributionService) {
        this.distributionService = distributionService;
    }

    @Transactional(readOnly = true)
    public List<DataCenterRecordResponse.MasterRef> getActiveSourcesDropdown() throws UnauthorizedException {
        accessService.getCurrentUser();
        if (leadSourceRepository == null) {
            return Collections.emptyList();
        }
        return leadSourceRepository.findAll().stream()
                .filter(s -> s != null && !s.isDeleted() && s.isActive())
                .sorted((a, b) -> String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName())))
                .map(s -> DataCenterRecordResponse.MasterRef.builder()
                        .id(s.getId())
                        .name(s.getName())
                        .code(s.getCode())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public DataCenterDashboardStatsResponse getDashboardStats(
            LocalDate fromDate,
            LocalDate toDate,
            UUID batchId,
            UUID collectedByUserId,
            UUID validatedByUserId,
            UUID communityOwnerUserId,
            String collectionSource,
            UUID gradeId,
            UUID boardId,
            UUID streamId,
            UUID courseTypeId,
            UUID programId,
            String specialization,
            DataCenterStage stage,
            DataCenterValidationStatus validationStatus) throws UnauthorizedException {

        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_DASHBOARD_VIEW,
                PermissionType.DATA_CENTER_VIEW_COLLECTION_STATS,
                PermissionType.DATA_CENTER_VIEW_VALIDATION_STATS,
                PermissionType.DATA_CENTER_VIEW_COMMUNITY_STATS,
                PermissionType.DATA_CENTER_VIEW_ALL);

        boolean adminOrAll = accessService.isAdminOrViewAll(authorities);
        boolean canColStats = adminOrAll || authorities.contains(PermissionType.DATA_CENTER_VIEW_COLLECTION_STATS.name());
        boolean canValStats = adminOrAll || authorities.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_STATS.name());
        boolean canComStats = adminOrAll || authorities.contains(PermissionType.DATA_CENTER_VIEW_COMMUNITY_STATS.name());

        Specification<DataCenterRecord> sharedFilter = buildBaseSpecification(
                fromDate, toDate, batchId, collectedByUserId, validatedByUserId, communityOwnerUserId,
                collectionSource, gradeId, boardId, streamId, courseTypeId, programId,
                specialization, null, stage, validationStatus, null);

        Long totalCollected = null;
        Long pendingValidation = null;
        Long validated = null;
        Long wrongNumber = null;
        Long badData = null;
        Long pendingCommunity = null;
        Long communityCompleted = null;
        Long readyForLeadTransfer = null;
        Long transferredToLeads = null;

        if (canColStats) {
            Specification<DataCenterRecord> colFilter = adminOrAll
                    ? sharedFilter
                    : sharedFilter.and((root, q, cb) ->
                            cb.equal(root.get("collectedByUser").get("id"), currentUser.getId()));
            totalCollected = recordRepository.count(colFilter);
        }

        if (canValStats) {
            Specification<DataCenterRecord> valAssignedFilter = adminOrAll
                    ? sharedFilter
                    : sharedFilter.and((root, q, cb) ->
                            cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId()));
            pendingValidation = recordRepository.count(valAssignedFilter.and((root, q, cb) -> cb.and(
                    root.get("currentStage").in(DataCenterStage.COLLECTED, DataCenterStage.VALIDATION),
                    cb.equal(root.get("validationStatus"), DataCenterValidationStatus.PENDING))));
            Specification<DataCenterRecord> validatedScopeFilter = adminOrAll
                    ? sharedFilter
                    : sharedFilter.and((root, q, cb) ->
                            cb.equal(root.get("validatedByUser").get("id"), currentUser.getId()));
            validated = recordRepository.count(validatedScopeFilter.and((root, q, cb) ->
                    cb.equal(root.get("validationStatus"), DataCenterValidationStatus.VALIDATED)));
            wrongNumber = recordRepository.count(valAssignedFilter.and((root, q, cb) ->
                    cb.equal(root.get("validationStatus"), DataCenterValidationStatus.WRONG_NUMBER)));
            badData = recordRepository.count(valAssignedFilter.and((root, q, cb) ->
                    cb.equal(root.get("validationStatus"), DataCenterValidationStatus.BAD)));
        }

        if (canComStats) {
            Specification<DataCenterRecord> communityBase = sharedFilter.and((root, q, cb) -> cb.and(
                    cb.equal(root.get("currentStage"), DataCenterStage.COMMUNITY),
                    cb.equal(root.get("validationStatus"), DataCenterValidationStatus.VALIDATED)));
            if (!adminOrAll) {
                communityBase = communityBase.and((root, q, cb) ->
                        cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId()));
            }
            pendingCommunity = recordRepository.count(communityBase.and((root, q, cb) ->
                    root.get("communityStatus").in(
                            DataCenterCommunityStatus.PENDING, DataCenterCommunityStatus.IN_PROGRESS)));
            communityCompleted = recordRepository.count(communityBase.and((root, q, cb) ->
                    cb.equal(root.get("communityStatus"), DataCenterCommunityStatus.COMPLETED)));
            readyForLeadTransfer = recordRepository.count(communityBase.and((root, q, cb) -> cb.and(
                    cb.equal(root.get("communityStatus"), DataCenterCommunityStatus.COMPLETED),
                    cb.equal(root.get("transferredToLead"), false))));
            transferredToLeads = recordRepository.count(communityBase.and((root, q, cb) ->
                    cb.equal(root.get("transferredToLead"), true)));
        }

        return DataCenterDashboardStatsResponse.builder()
                .totalCollected(totalCollected)
                .pendingValidation(pendingValidation)
                .validated(validated)
                .wrongNumber(wrongNumber)
                .badData(badData)
                .pendingCommunity(pendingCommunity)
                .communityCompleted(communityCompleted)
                .readyForLeadTransfer(readyForLeadTransfer)
                .transferredToLeads(transferredToLeads)
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterRecordResponse> getCollectedRecords(
            int page, int size, String sortBy, String sortDir,
            String search, UUID batchId, LocalDate fromDate, LocalDate toDate,
            UUID gradeId, UUID boardId, UUID streamId) throws UnauthorizedException {

        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_VIEW_COLLECTED, PermissionType.DATA_CENTER_VIEW_ALL);
        boolean adminOrAll = accessService.isAdminOrViewAll(authorities);

        Specification<DataCenterRecord> spec = buildBaseSpecification(
                fromDate, toDate, batchId, null, null, null, null,
                gradeId, boardId, streamId, null, null, null, null,
                DataCenterStage.COLLECTED, null, search);

        if (!adminOrAll) {
            spec = spec.and((root, q, cb) ->
                    cb.equal(root.get("collectedByUser").get("id"), currentUser.getId()));
        }

        return executePagedQuery(spec, DataCenterStage.COLLECTED, page, size, sortBy, sortDir, authorities);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterRecordResponse> getValidationQueue(
            int page, int size, String sortBy, String sortDir,
            String search, UUID batchId, DataCenterValidationStatus validationStatus,
            LocalDate fromDate, LocalDate toDate, UUID gradeId, UUID boardId, UUID streamId)
            throws UnauthorizedException {

        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE, PermissionType.DATA_CENTER_VIEW_ALL);

        Specification<DataCenterRecord> spec = buildBaseSpecification(
                fromDate, toDate, batchId, null, null, null, null,
                gradeId, boardId, streamId, null, null, null, null,
                null, validationStatus, search);

        // Validation queue strictly includes COLLECTED and VALIDATION stages (never COMMUNITY)
        spec = spec.and((root, q, cb) ->
                root.get("currentStage").in(DataCenterStage.COLLECTED, DataCenterStage.VALIDATION));

        // Strict user-level isolation: non-admin Validators view ONLY records assigned to them
        if (!accessService.isAdminOrViewAll(authorities)) {
            spec = spec.and((root, q, cb) ->
                    cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId()));
        }

        return executePagedQuery(spec, DataCenterStage.VALIDATION, page, size, sortBy, sortDir, authorities);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterRecordResponse> getCommunityQueue(
            int page, int size, String sortBy, String sortDir,
            String search, DataCenterCommunityStatus communityStatus, Boolean transferredToLead,
            LocalDate fromDate, LocalDate toDate, UUID gradeId, UUID boardId, UUID streamId,
            UUID courseTypeId, UUID programId) throws UnauthorizedException {

        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_VIEW_COMMUNITY, PermissionType.DATA_CENTER_VIEW_ALL);

        Specification<DataCenterRecord> spec = buildBaseSpecification(
                fromDate, toDate, null, null, null, null, null,
                gradeId, boardId, streamId, courseTypeId, programId, null, null,
                DataCenterStage.COMMUNITY, null, search);

        spec = spec.and((root, q, cb) -> cb.and(
                cb.equal(root.get("validationStatus"), DataCenterValidationStatus.VALIDATED),
                cb.notEqual(root.get("communityStatus"), DataCenterCommunityStatus.NOT_STARTED)));
        if (communityStatus != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("communityStatus"), communityStatus));
        }
        if (transferredToLead != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("transferredToLead"), transferredToLead));
        }
        // Strict user-level isolation: non-admin Community users view ONLY Community records assigned to them
        if (!accessService.isAdminOrViewAll(authorities)) {
            spec = spec.and((root, q, cb) ->
                    cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId()));
        }

        return executePagedQuery(spec, DataCenterStage.COMMUNITY, page, size, sortBy, sortDir, authorities);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterRecordResponse> getAllRecords(
            int page, int size, String sortBy, String sortDir,
            String search, DataCenterStage stage, DataCenterValidationStatus validationStatus,
            DataCenterCommunityStatus communityStatus, UUID batchId, UUID assignedUserId,
            LocalDate fromDate, LocalDate toDate, UUID gradeId, UUID boardId, UUID streamId,
            UUID courseTypeId, UUID programId) throws UnauthorizedException {

        accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requirePermission(PermissionType.DATA_CENTER_VIEW_ALL);

        Specification<DataCenterRecord> spec = buildBaseSpecification(
                fromDate, toDate, batchId, null, null, null, null,
                gradeId, boardId, streamId, courseTypeId, programId, null, assignedUserId,
                stage, validationStatus, search);
        if (communityStatus != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("communityStatus"), communityStatus));
        }

        return executePagedQuery(spec, stage, page, size, sortBy, sortDir, authorities);
    }

    @Transactional(readOnly = true)
    public DataCenterRecordResponse getRecordById(UUID id) throws UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);
        return fieldSecurityService.sanitizeResponse(toResponse(record), record.getCurrentStage(), authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse createCollectedRecord(DataCenterRecordRequest request)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_CREATE_COLLECTED, PermissionType.DATA_CENTER_VIEW_ALL);

        if (request == null || request.getStudentPhone() == null || request.getStudentPhone().isBlank()) {
            throw new BadRequestException("Student phone number is mandatory in the Collected Data stage.");
        }
        String normalizedPhone = normalizeAndValidatePhone(request.getStudentPhone());

        DataCenterRecord existingDup = recordRepository.findByNormalizedPhone(normalizedPhone).orElse(null);
        if (existingDup != null) {
            throw new BadRequestException("Duplicate student phone number: existing record "
                    + existingDup.getRecordCode() + " already exists in stage " + existingDup.getCurrentStage().name() + ".");
        }

        validateStateCityCombination(request.getState(), request.getCity());
        validateStateCityCombination(request.getPreferredStudyState(), request.getPreferredStudyCity());

        LeadSource resolvedSource = resolveRequiredActiveSource(request);

        DataCenterRecord record = new DataCenterRecord();
        record.setRecordCode(generateUniqueRecordCode());
        record.setCurrentStage(DataCenterStage.COLLECTED);
        record.setValidationStatus(DataCenterValidationStatus.PENDING);
        record.setCommunityStatus(DataCenterCommunityStatus.NOT_STARTED);
        record.setOriginalCollectedPhone(request.getStudentPhone().trim());
        record.setStudentPhone(request.getStudentPhone().trim());
        record.setNormalizedPhone(normalizedPhone);
        record.setPhoneOwnershipType(request.getPhoneOwnershipType() != null
                ? request.getPhoneOwnershipType() : DataCenterPhoneOwnership.UNKNOWN);
        record.setCollectedByUser(currentUser);
        record.setCollectedAt(LocalDateTime.now());
        record.setCurrentAssignedUser(null);
        record.setCreatedBy(currentUser.getUsername());
        record.setUpdatedBy(currentUser.getUsername());

        applyRequestFields(record, request, currentUser, false);
        if (resolvedSource != null) {
            record.setSource(resolvedSource);
            record.setCollectionSource(resolvedSource.getName());
            if (!hasText(record.getOriginalImportSource())) {
                record.setOriginalImportSource(resolvedSource.getName());
            }
        }
        fieldSecurityService.validateMandatoryFieldsForStage(record, DataCenterStage.COLLECTED);

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordStageHistory(saved, null, DataCenterStage.COLLECTED,
                null, DataCenterValidationStatus.PENDING,
                null, DataCenterCommunityStatus.NOT_STARTED,
                "Initial collection", request.getSourceRemarks(), currentUser);
        recordAudit(saved, DataCenterAuditActionType.CREATED, currentUser, null,
                "Collected student record created (" + saved.getRecordCode() + ")");

        if (distributionService != null) {
            User assignedValidator = distributionService.distributeForValidationIfEnabled(
                    saved, "COLLECTION_CREATE", currentUser);
            if (assignedValidator != null) {
                saved.setCurrentAssignedUser(assignedValidator);
            }
        }

        return fieldSecurityService.sanitizeResponse(toResponse(saved), saved.getCurrentStage(), authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse updateCollectedRecord(UUID id, DataCenterRecordRequest request)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_UPDATE_COLLECTED, PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        if (record.getCurrentStage() != DataCenterStage.COLLECTED && !accessService.isAdminOrViewAll(authorities)) {
            throw new BadRequestException("Only Collected-stage records can be edited by Collection team.");
        }

        fieldSecurityService.validateFieldUpdates(record, request, record.getCurrentStage(), authorities);
        applyValidatedUpdatesWithPhoneAndLocationChecks(record, request, currentUser);
        fieldSecurityService.validateMandatoryFieldsForStage(record, DataCenterStage.COLLECTED);
        record.setUpdatedBy(currentUser.getUsername());

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordAudit(saved, DataCenterAuditActionType.UPDATED, currentUser, null,
                "Collected record updated by " + currentUser.getUsername());
        return fieldSecurityService.sanitizeResponse(toResponse(saved), saved.getCurrentStage(), authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse updateValidationRecord(UUID id, DataCenterRecordRequest request)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_UPDATE_VALIDATION_DATA, PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        if (record.getCurrentStage() == DataCenterStage.COMMUNITY && !accessService.isAdminOrViewAll(authorities)) {
            throw new BadRequestException("Validation users cannot modify records that have already moved to Community.");
        }

        fieldSecurityService.validateFieldUpdates(record, request, DataCenterStage.VALIDATION, authorities);
        applyValidatedUpdatesWithPhoneAndLocationChecks(record, request, currentUser);
        if (record.getCurrentStage() == DataCenterStage.COLLECTED) {
            record.setCurrentStage(DataCenterStage.VALIDATION);
        }
        record.setValidatedByUser(currentUser);
        record.setCurrentAssignedUser(currentUser);
        record.setLastContactedAt(request.getLastContactedAt() != null ? request.getLastContactedAt() : LocalDateTime.now());
        record.setUpdatedBy(currentUser.getUsername());

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordAudit(saved, DataCenterAuditActionType.UPDATED, currentUser, null,
                "Validation details saved by " + currentUser.getUsername());
        return fieldSecurityService.sanitizeResponse(toResponse(saved), DataCenterStage.VALIDATION, authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse applyValidationOutcome(UUID id, DataCenterValidationDecisionRequest decision)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();

        if (decision == null || decision.getOutcome() == null || decision.getOutcome() == DataCenterValidationStatus.PENDING) {
            throw new BadRequestException("Validation outcome must be VALIDATED, WRONG_NUMBER, or BAD.");
        }

        if (decision.getOutcome() == DataCenterValidationStatus.VALIDATED) {
            accessService.requireAnyPermission(PermissionType.DATA_CENTER_MARK_VALIDATED, PermissionType.DATA_CENTER_VIEW_ALL);
        } else if (decision.getOutcome() == DataCenterValidationStatus.WRONG_NUMBER) {
            accessService.requireAnyPermission(PermissionType.DATA_CENTER_MARK_WRONG_NUMBER, PermissionType.DATA_CENTER_VIEW_ALL);
        } else if (decision.getOutcome() == DataCenterValidationStatus.BAD) {
            accessService.requireAnyPermission(PermissionType.DATA_CENTER_MARK_BAD, PermissionType.DATA_CENTER_VIEW_ALL);
        }

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        if (record.getCurrentStage() == DataCenterStage.COMMUNITY && !accessService.isAdminOrViewAll(authorities)) {
            throw new BadRequestException("Record has already completed Validation and moved to Community.");
        }

        if (decision.getUpdates() != null) {
            fieldSecurityService.validateFieldUpdates(record, decision.getUpdates(), DataCenterStage.VALIDATION, authorities);
            applyValidatedUpdatesWithPhoneAndLocationChecks(record, decision.getUpdates(), currentUser);
        }
        DataCenterStage fromStage = record.getCurrentStage();
        DataCenterValidationStatus fromVal = record.getValidationStatus();
        DataCenterCommunityStatus fromCom = record.getCommunityStatus();

        DataCenterAuditActionType actionType;
        if (decision.getOutcome() == DataCenterValidationStatus.VALIDATED) {
            // Backend independent enforcement of mandatory validation fields + State/City sync BEFORE setting metadata or transitioning
            fieldSecurityService.validateMandatoryFieldsForStage(record, DataCenterStage.VALIDATION);
            validateStateCityCombination(record.getState(), record.getCity());

            if (decision.getValidationRemarks() != null) {
                record.setValidationRemarks(decision.getValidationRemarks().trim());
            }
            record.setValidatedByUser(currentUser);
            record.setValidatedAt(LocalDateTime.now());
            record.setLastContactedAt(LocalDateTime.now());
            record.setUpdatedBy(currentUser.getUsername());
            record.setCurrentStage(DataCenterStage.COMMUNITY);
            record.setValidationStatus(DataCenterValidationStatus.VALIDATED);
            if (record.getCommunityStatus() == DataCenterCommunityStatus.NOT_STARTED) {
                record.setCommunityStatus(DataCenterCommunityStatus.PENDING);
            }
            record.setRejectionReason(null);
            record.setCurrentAssignedUser(null); // Ready in Community queue unless explicitly assigned
            actionType = DataCenterAuditActionType.MARKED_VALIDATED;
        } else {
            String candidateRejection = decision.getRejectionReason() != null
                    ? decision.getRejectionReason().trim() : record.getRejectionReason();
            String candidateRemarks = decision.getValidationRemarks() != null
                    ? decision.getValidationRemarks().trim() : record.getValidationRemarks();
            String effectiveReason = hasText(candidateRejection) ? candidateRejection : candidateRemarks;
            if (!hasText(effectiveReason)) {
                throw new BadRequestException("Reason or remark is required when marking a record as " + decision.getOutcome().name());
            }
            if (decision.getValidationRemarks() != null) {
                record.setValidationRemarks(candidateRemarks);
            }
            if (decision.getRejectionReason() != null) {
                record.setRejectionReason(candidateRejection);
            }
            record.setValidatedByUser(currentUser);
            record.setValidatedAt(LocalDateTime.now());
            record.setLastContactedAt(LocalDateTime.now());
            record.setUpdatedBy(currentUser.getUsername());
            record.setCurrentStage(DataCenterStage.VALIDATION);
            record.setValidationStatus(decision.getOutcome());
            actionType = decision.getOutcome() == DataCenterValidationStatus.WRONG_NUMBER
                    ? DataCenterAuditActionType.MARKED_WRONG_NUMBER
                    : DataCenterAuditActionType.MARKED_BAD;
        }

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordStageHistory(saved, fromStage, saved.getCurrentStage(),
                fromVal, saved.getValidationStatus(),
                fromCom, saved.getCommunityStatus(),
                decision.getRejectionReason(), decision.getValidationRemarks(), currentUser);
        recordAudit(saved, actionType, currentUser, null,
                "Validation outcome set to " + decision.getOutcome().name()
                        + (hasText(decision.getRejectionReason()) ? " (" + decision.getRejectionReason() + ")" : ""));

        if (decision.getOutcome() == DataCenterValidationStatus.VALIDATED && distributionService != null) {
            User assignedCommunity = distributionService.distributeForCommunityIfEnabled(
                    saved, "VALIDATION_APPROVED", currentUser);
            if (assignedCommunity != null) {
                saved.setCurrentAssignedUser(assignedCommunity);
            }
        }

        DataCenterStage responseStageView = accessService.isAdminOrViewAll(authorities)
                ? saved.getCurrentStage()
                : DataCenterStage.VALIDATION;
        return fieldSecurityService.sanitizeResponse(toResponse(saved), responseStageView, authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse updateCommunityRecord(UUID id, DataCenterRecordRequest request)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_UPDATE_COMMUNITY_DATA, PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        if (record.getCurrentStage() != DataCenterStage.COMMUNITY) {
            throw new BadRequestException("Only validated records in the Community stage can be enriched here.");
        }

        fieldSecurityService.validateFieldUpdates(record, request, DataCenterStage.COMMUNITY, authorities);
        applyValidatedUpdatesWithPhoneAndLocationChecks(record, request, currentUser);

        if (record.getCommunityStatus() == DataCenterCommunityStatus.PENDING) {
            record.setCommunityStatus(DataCenterCommunityStatus.IN_PROGRESS);
        }
        record.setCommunityOwnerUser(currentUser);
        record.setCommunityUpdatedAt(LocalDateTime.now());
        record.setCurrentAssignedUser(currentUser);
        record.setLastContactedAt(request.getLastContactedAt() != null ? request.getLastContactedAt() : LocalDateTime.now());
        record.setUpdatedBy(currentUser.getUsername());

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordAudit(saved, DataCenterAuditActionType.UPDATED, currentUser, null,
                "Community enrichment details updated by " + currentUser.getUsername());
        return fieldSecurityService.sanitizeResponse(toResponse(saved), DataCenterStage.COMMUNITY, authorities);
    }

    @Transactional(rollbackFor = Exception.class)
    public DataCenterRecordResponse markCommunityComplete(UUID id, DataCenterCommunityCompletionRequest request)
            throws BadRequestException, UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_MARK_COMMUNITY, PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        if (record.getCurrentStage() != DataCenterStage.COMMUNITY
                || record.getValidationStatus() != DataCenterValidationStatus.VALIDATED) {
            throw new BadRequestException("Only validated Community-stage records can be marked Community Complete.");
        }

        if (request != null && request.getUpdates() != null) {
            fieldSecurityService.validateFieldUpdates(record, request.getUpdates(), DataCenterStage.COMMUNITY, authorities);
            applyValidatedUpdatesWithPhoneAndLocationChecks(record, request.getUpdates(), currentUser);
        }
        if (request != null && request.getCommunityRemarks() != null) {
            record.setCommunityRemarks(request.getCommunityRemarks().trim());
        }

        fieldSecurityService.validateMandatoryFieldsForStage(record, DataCenterStage.COMMUNITY);

        DataCenterCommunityStatus prevStatus = record.getCommunityStatus();
        if (!record.isTransferredToLead()) {
            record.setCommunityStatus(DataCenterCommunityStatus.COMPLETED);
        }
        record.setCommunityOwnerUser(currentUser);
        record.setCommunityUpdatedAt(LocalDateTime.now());
        record.setCurrentAssignedUser(currentUser);
        record.setLastContactedAt(LocalDateTime.now());
        record.setUpdatedBy(currentUser.getUsername());

        DataCenterRecord saved = recordRepository.saveAndFlush(record);
        recordStageHistory(saved, DataCenterStage.COMMUNITY, DataCenterStage.COMMUNITY,
                saved.getValidationStatus(), saved.getValidationStatus(),
                prevStatus, saved.getCommunityStatus(),
                "Community enrichment completed", saved.getCommunityRemarks(), currentUser);
        recordAudit(saved, DataCenterAuditActionType.COMMUNITY_COMPLETED, currentUser, null,
                "Community enrichment marked COMPLETED (awaiting controlled Lead transfer)");

        return fieldSecurityService.sanitizeResponse(toResponse(saved), DataCenterStage.COMMUNITY, authorities);
    }

    @Transactional
    public DataCenterRecordResponse assignStageOwner(UUID id, DataCenterAssignmentRequest request)
            throws BadRequestException, UnauthorizedException {
        User actor = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_MANAGE_STAGE_ASSIGNMENTS, PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + id));
        User targetUser = userRepository.findById(request.getAssignedToUserId())
                .filter(u -> !u.isDeleted() && u.isActive())
                .orElseThrow(() -> new ResourcesNotFoundException("Target user not found or inactive: " + request.getAssignedToUserId()));

        User prevOwner = record.getCurrentAssignedUser();
        record.setCurrentAssignedUser(targetUser);
        if (request.getStage() == DataCenterStage.VALIDATION) {
            record.setValidatedByUser(targetUser);
        } else if (request.getStage() == DataCenterStage.COMMUNITY) {
            record.setCommunityOwnerUser(targetUser);
        }
        record.setUpdatedBy(actor.getUsername());
        DataCenterRecord saved = recordRepository.saveAndFlush(record);

        assignmentRepository.save(DataCenterRecordAssignment.builder()
                .record(saved)
                .stage(request.getStage())
                .previousOwnerUser(prevOwner)
                .newOwnerUser(targetUser)
                .assignedByUser(actor)
                .remarks(request.getRemarks())
                .assignedAt(LocalDateTime.now())
                .build());

        recordAudit(saved, DataCenterAuditActionType.ASSIGNED, actor, null,
                "Assigned " + request.getStage().name() + " ownership to " + targetUser.getUsername());

        return fieldSecurityService.sanitizeResponse(toResponse(saved), saved.getCurrentStage(), authorities);
    }

    @Transactional(readOnly = true)
    public List<DataCenterStageHistoryResponse> getStageHistory(UUID recordId) throws UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(recordId)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + recordId));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        return stageHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByChangedAtDesc(recordId).stream()
                .map(h -> DataCenterStageHistoryResponse.builder()
                        .id(h.getId())
                        .recordId(recordId)
                        .fromStage(h.getFromStage())
                        .toStage(h.getToStage())
                        .fromValidationStatus(h.getFromValidationStatus())
                        .toValidationStatus(h.getToValidationStatus())
                        .fromCommunityStatus(h.getFromCommunityStatus())
                        .toCommunityStatus(h.getToCommunityStatus())
                        .reason(h.getReason())
                        .remarks(h.getRemarks())
                        .changedByUsername(h.getChangedByUsername())
                        .changedAt(h.getChangedAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DataCenterAuditHistoryResponse> getAuditHistory(UUID recordId) throws UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_VIEW_AUDIT,
                PermissionType.DATA_CENTER_VIEW_ALL,
                PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE,
                PermissionType.DATA_CENTER_VIEW_COMMUNITY);

        DataCenterRecord record = recordRepository.findByIdAndIsDeletedFalse(recordId)
                .orElseThrow(() -> new ResourcesNotFoundException("Data Center record not found with id: " + recordId));
        accessService.validateRecordReadAccess(record, currentUser, authorities);

        return auditHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByActionAtDesc(recordId).stream()
                .map(a -> DataCenterAuditHistoryResponse.builder()
                        .id(a.getId())
                        .recordId(recordId)
                        .actionType(a.getActionType())
                        .actorUsername(a.getActorUsername())
                        .fieldChangesJson(a.getFieldChangesJson())
                        .details(a.getDetails())
                        .actionAt(a.getActionAt())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DataCenterStageFieldConfigDTO> getStageFieldConfigs(DataCenterStage stage) throws UnauthorizedException {
        accessService.getCurrentUser();
        List<DataCenterStageFieldConfig> list = stage != null
                ? stageFieldConfigRepository.findByStageAndIsDeletedFalseOrderByDisplayOrderAsc(stage)
                : stageFieldConfigRepository.findByIsDeletedFalseOrderByStageAscDisplayOrderAsc();
        return list.stream().map(accessService::toConfigDto).toList();
    }

    @Transactional
    public List<DataCenterStageFieldConfigDTO> updateStageFieldConfigs(List<DataCenterStageFieldConfigDTO> configs)
            throws BadRequestException, UnauthorizedException {
        User actor = accessService.getCurrentUser();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_MANAGE_FIELD_PERMISSIONS,
                PermissionType.DATA_CENTER_MANAGE_CONFIGURATION);

        if (configs == null || configs.isEmpty()) {
            throw new BadRequestException("At least one stage field configuration item is required.");
        }
        List<DataCenterStageFieldConfigDTO> updated = new ArrayList<>();
        for (DataCenterStageFieldConfigDTO dto : configs) {
            if (dto.getStage() == null || !hasText(dto.getFieldKey())) {
                continue;
            }
            DataCenterStageFieldConfig cfg = stageFieldConfigRepository
                    .findByStageAndFieldKeyAndIsDeletedFalse(dto.getStage(), dto.getFieldKey().trim())
                    .orElseGet(() -> DataCenterStageFieldConfig.builder()
                            .stage(dto.getStage())
                            .fieldKey(dto.getFieldKey().trim())
                            .fieldLabel(hasText(dto.getFieldLabel()) ? dto.getFieldLabel().trim() : dto.getFieldKey().trim())
                            .fieldGroup(dto.getFieldGroup())
                            .displayOrder(dto.getDisplayOrder())
                            .build());
            cfg.setMandatoryForCompletion(dto.isMandatoryForCompletion());
            cfg.setVisibleByDefault(dto.isVisibleByDefault());
            cfg.setEditableByDefault(dto.isEditableByDefault());
            if (hasText(dto.getFieldLabel())) cfg.setFieldLabel(dto.getFieldLabel().trim());
            if (hasText(dto.getFieldGroup())) cfg.setFieldGroup(dto.getFieldGroup().trim());
            cfg.setUpdatedBy(actor.getUsername());
            updated.add(accessService.toConfigDto(stageFieldConfigRepository.save(cfg)));
        }
        return updated;
    }

    @Transactional(readOnly = true)
    public String exportRecordsCsv(
            DataCenterStage stage,
            DataCenterValidationStatus validationStatus,
            DataCenterCommunityStatus communityStatus,
            String search) throws UnauthorizedException {

        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_EXPORT, PermissionType.DATA_CENTER_VIEW_ALL);

        Specification<DataCenterRecord> spec = buildBaseSpecification(
                null, null, null, null, null, null, null,
                null, null, null, null, null, null, null,
                stage, validationStatus, search);
        if (communityStatus != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("communityStatus"), communityStatus));
        }
        if (!accessService.isAdminOrViewAll(authorities)) {
            if (stage == DataCenterStage.COLLECTED) {
                spec = spec.and((root, q, cb) -> cb.and(
                        cb.equal(root.get("currentStage"), DataCenterStage.COLLECTED),
                        cb.equal(root.get("collectedByUser").get("id"), currentUser.getId())));
            } else if (stage == DataCenterStage.VALIDATION) {
                spec = spec.and((root, q, cb) -> cb.and(
                        root.get("currentStage").in(DataCenterStage.COLLECTED, DataCenterStage.VALIDATION),
                        cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId())));
            } else if (stage == DataCenterStage.COMMUNITY) {
                spec = spec.and((root, q, cb) -> cb.and(
                        cb.equal(root.get("currentStage"), DataCenterStage.COMMUNITY),
                        cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId())));
            } else {
                boolean canCol = authorities.contains(PermissionType.DATA_CENTER_VIEW_COLLECTED.name());
                boolean canVal = authorities.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name());
                boolean canCom = authorities.contains(PermissionType.DATA_CENTER_VIEW_COMMUNITY.name());
                spec = spec.and((root, q, cb) -> {
                    List<Predicate> allowed = new ArrayList<>();
                    if (canCol) {
                        allowed.add(cb.and(
                                cb.equal(root.get("currentStage"), DataCenterStage.COLLECTED),
                                cb.equal(root.get("collectedByUser").get("id"), currentUser.getId())));
                    }
                    if (canVal) {
                        allowed.add(cb.and(
                                root.get("currentStage").in(DataCenterStage.COLLECTED, DataCenterStage.VALIDATION),
                                cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId())));
                    }
                    if (canCom) {
                        allowed.add(cb.and(
                                cb.equal(root.get("currentStage"), DataCenterStage.COMMUNITY),
                                cb.equal(root.get("currentAssignedUser").get("id"), currentUser.getId())));
                    }
                    return allowed.isEmpty() ? cb.disjunction() : cb.or(allowed.toArray(new Predicate[0]));
                });
            }
        }

        List<DataCenterRecordResponse> rows = recordRepository.findAll(
                        spec, PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "createdAt")))
                .getContent().stream()
                .map(r -> fieldSecurityService.sanitizeResponse(toResponse(r), r.getCurrentStage(), authorities))
                .toList();

        Map<String, Boolean> readable = fieldSecurityService.computeReadableFieldMap(authorities);
        List<String> headers = new ArrayList<>();
        headers.add("Record Code");
        headers.add("Stage");
        headers.add("Validation Status");
        headers.add("Community Status");
        if (Boolean.TRUE.equals(readable.get("fullName"))) headers.add("Student Name");
        if (Boolean.TRUE.equals(readable.get("studentPhone"))) headers.add("Student Phone");
        if (Boolean.TRUE.equals(readable.get("parentGuardianPhone"))) headers.add("Parent Phone");
        if (Boolean.TRUE.equals(readable.get("alternatePhoneNumber"))) headers.add("Alternate Phone");
        if (Boolean.TRUE.equals(readable.get("email"))) headers.add("Email");
        if (Boolean.TRUE.equals(readable.get("city"))) headers.add("City");
        if (Boolean.TRUE.equals(readable.get("state"))) headers.add("State");
        if (Boolean.TRUE.equals(readable.get("grade"))) headers.add("Grade");
        if (Boolean.TRUE.equals(readable.get("board"))) headers.add("Board");
        if (Boolean.TRUE.equals(readable.get("stream"))) headers.add("Stream");
        if (Boolean.TRUE.equals(readable.get("school"))) headers.add("School");
        if (Boolean.TRUE.equals(readable.get("course"))) headers.add("Course");
        if (Boolean.TRUE.equals(readable.get("program"))) headers.add("Program");
        if (Boolean.TRUE.equals(readable.get("specialization"))) headers.add("Specialization");
        if (Boolean.TRUE.equals(readable.get("collectionSource"))) headers.add("Collection Source");
        if (Boolean.TRUE.equals(readable.get("validationRemarks"))) headers.add("Validation Remarks");
        if (Boolean.TRUE.equals(readable.get("communityRemarks"))) headers.add("Community Remarks");
        headers.add("Transferred To Lead");
        headers.add("Transferred Lead Code");

        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", headers)).append('\n');
        for (DataCenterRecordResponse r : rows) {
            List<String> cells = new ArrayList<>();
            cells.add(csvCell(r.getRecordCode()));
            cells.add(csvCell(r.getCurrentStage() != null ? r.getCurrentStage().name() : ""));
            cells.add(csvCell(r.getValidationStatus() != null ? r.getValidationStatus().name() : ""));
            cells.add(csvCell(r.getCommunityStatus() != null ? r.getCommunityStatus().name() : ""));
            if (Boolean.TRUE.equals(readable.get("fullName"))) cells.add(csvCell(r.getFullName()));
            if (Boolean.TRUE.equals(readable.get("studentPhone"))) cells.add(csvCell(r.getStudentPhone()));
            if (Boolean.TRUE.equals(readable.get("parentGuardianPhone"))) cells.add(csvCell(r.getParentGuardianPhone()));
            if (Boolean.TRUE.equals(readable.get("alternatePhoneNumber"))) cells.add(csvCell(r.getAlternatePhoneNumber()));
            if (Boolean.TRUE.equals(readable.get("email"))) cells.add(csvCell(r.getEmail()));
            if (Boolean.TRUE.equals(readable.get("city"))) cells.add(csvCell(r.getCity()));
            if (Boolean.TRUE.equals(readable.get("state"))) cells.add(csvCell(r.getState()));
            if (Boolean.TRUE.equals(readable.get("grade"))) cells.add(csvCell(r.getGrade() != null ? r.getGrade().getName() : ""));
            if (Boolean.TRUE.equals(readable.get("board"))) cells.add(csvCell(r.getBoard() != null ? r.getBoard().getName() : ""));
            if (Boolean.TRUE.equals(readable.get("stream"))) cells.add(csvCell(r.getStream() != null ? r.getStream().getName() : ""));
            if (Boolean.TRUE.equals(readable.get("school"))) cells.add(csvCell(r.getSchool()));
            if (Boolean.TRUE.equals(readable.get("course"))) cells.add(csvCell(r.getCourse() != null ? r.getCourse().getName() : ""));
            if (Boolean.TRUE.equals(readable.get("program"))) cells.add(csvCell(r.getProgram() != null ? r.getProgram().getName() : ""));
            if (Boolean.TRUE.equals(readable.get("specialization"))) cells.add(csvCell(r.getSpecialization()));
            if (Boolean.TRUE.equals(readable.get("collectionSource"))) cells.add(csvCell(r.getCollectionSource()));
            if (Boolean.TRUE.equals(readable.get("validationRemarks"))) cells.add(csvCell(r.getValidationRemarks()));
            if (Boolean.TRUE.equals(readable.get("communityRemarks"))) cells.add(csvCell(r.getCommunityRemarks()));
            cells.add(csvCell(String.valueOf(r.isTransferredToLead())));
            cells.add(csvCell(r.getTransferredLeadCode()));
            sb.append(String.join(",", cells)).append('\n');
        }
        return sb.toString();
    }

    public String normalizeAndValidatePhone(String rawPhone) throws BadRequestException {
        if (!hasText(rawPhone)) {
            throw new BadRequestException("Student phone number is required.");
        }
        String norm = deduplicationService.normalizePhone(rawPhone);
        if (!hasText(norm) || norm.length() < 10) {
            throw new BadRequestException("Invalid phone number '" + rawPhone + "'. Must contain at least 10 digits.");
        }
        return norm;
    }

    public void validateStateCityCombination(String state, String city) throws BadRequestException {
        if (hasText(state)) {
            if (!locationService.isValidState(state)) {
                throw new BadRequestException("Invalid State selected: '" + state + "'");
            }
            if (hasText(city) && !locationService.isValidStateAndCity(state, city)) {
                throw new BadRequestException("Invalid State/City combination: City '" + city
                        + "' does not belong to State '" + state + "'.");
            }
        } else if (hasText(city)) {
            throw new BadRequestException("State must be selected when specifying City '" + city + "'.");
        }
    }

    private void applyValidatedUpdatesWithPhoneAndLocationChecks(
            DataCenterRecord record,
            DataCenterRecordRequest request,
            User actor) throws BadRequestException {

        // Handle phone number confirmation / parent-number replacement with full audit history
        if (request.getStudentPhone() != null && hasText(request.getStudentPhone())) {
            String newNormPhone = normalizeAndValidatePhone(request.getStudentPhone());
            String oldPhone = record.getStudentPhone();
            String oldNormPhone = record.getNormalizedPhone();
            if (!Objects.equals(oldNormPhone, newNormPhone)) {
                if (recordRepository.existsByNormalizedPhoneAndIdNot(newNormPhone, record.getId())) {
                    throw new BadRequestException("Another Data Center record already exists with normalized phone: " + newNormPhone);
                }
                if (!hasText(record.getOriginalCollectedPhone())) {
                    record.setOriginalCollectedPhone(oldPhone);
                }
                if (request.getPhoneOwnershipType() == DataCenterPhoneOwnership.PARENT_GUARDIAN
                        && !hasText(request.getParentGuardianPhone())
                        && !hasText(record.getParentGuardianPhone())) {
                    record.setParentGuardianPhone(oldPhone);
                }
                record.setStudentPhone(request.getStudentPhone().trim());
                record.setNormalizedPhone(newNormPhone);

                Map<String, String> change = new LinkedHashMap<>();
                change.put("previousStudentPhone", oldPhone);
                change.put("newStudentPhone", record.getStudentPhone());
                change.put("originalCollectedPhone", record.getOriginalCollectedPhone());
                recordAudit(record, DataCenterAuditActionType.PHONE_CHANGED, actor, toJson(change),
                        "Student phone changed from " + oldPhone + " to " + record.getStudentPhone());
            }
        }

        if (request.getPhoneOwnershipType() != null) {
            record.setPhoneOwnershipType(request.getPhoneOwnershipType());
        }

        String nextState = request.getState() != null ? request.getState() : record.getState();
        String nextCity = request.getCity() != null ? request.getCity() : record.getCity();
        if (request.getState() != null || request.getCity() != null) {
            validateStateCityCombination(nextState, nextCity);
        }

        if (request.getPreferredStudyState() != null || request.getPreferredStudyCity() != null) {
            String nextPrefState = request.getPreferredStudyState() != null
                    ? request.getPreferredStudyState() : record.getPreferredStudyState();
            String nextPrefCity = request.getPreferredStudyCity() != null
                    ? request.getPreferredStudyCity() : record.getPreferredStudyCity();
            validateStateCityCombination(nextPrefState, nextPrefCity);
        }

        applyRequestFields(record, request, actor, true);
    }

    private void applyRequestFields(
            DataCenterRecord record,
            DataCenterRecordRequest request,
            User actor,
            boolean applyBasicContactFields) throws BadRequestException {

        if (request.getFullName() != null) record.setFullName(trimOrNull(request.getFullName()));
        if (request.getParentGuardianPhone() != null) record.setParentGuardianPhone(trimOrNull(request.getParentGuardianPhone()));
        if (request.getAlternatePhoneNumber() != null) record.setAlternatePhoneNumber(trimOrNull(request.getAlternatePhoneNumber()));
        if (request.getEmail() != null) record.setEmail(trimOrNull(request.getEmail()));
        if (request.getCity() != null) record.setCity(trimOrNull(request.getCity()));
        if (request.getState() != null) record.setState(trimOrNull(request.getState()));
        if (request.getCountry() != null) record.setCountry(trimOrNull(request.getCountry()));
        if (request.getAddress() != null) record.setAddress(trimOrNull(request.getAddress()));
        if (request.getDateOfBirth() != null) record.setDateOfBirth(request.getDateOfBirth());
        if (request.getGender() != null) record.setGender(trimOrNull(request.getGender()));
        if (request.getPreferredStudyState() != null) record.setPreferredStudyState(trimOrNull(request.getPreferredStudyState()));
        if (request.getPreferredStudyCity() != null) record.setPreferredStudyCity(trimOrNull(request.getPreferredStudyCity()));

        if (request.getGradeId() != null) {
            Grade g = gradeRepository.findById(request.getGradeId()).filter(x -> !x.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Grade not found: " + request.getGradeId()));
            record.setGrade(g);
        }
        if (request.getBoardId() != null) {
            Board b = boardRepository.findById(request.getBoardId()).filter(x -> !x.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Board not found: " + request.getBoardId()));
            record.setBoard(b);
        }
        if (request.getStreamId() != null) {
            Stream s = streamRepository.findById(request.getStreamId()).filter(x -> !x.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Stream not found: " + request.getStreamId()));
            record.setStream(s);
        }
        if (request.getCourseTypeId() != null) {
            CourseType ct = courseTypeRepository.findById(request.getCourseTypeId()).filter(x -> !x.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Course type not found: " + request.getCourseTypeId()));
            record.setCourseType(ct);
        }
        if (request.getCourseId() != null) {
            Course c = courseRepository.findById(request.getCourseId()).filter(x -> !x.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Course not found: " + request.getCourseId()));
            record.setCourse(c);
            if (c.getCourseType() != null && record.getCourseType() == null) {
                record.setCourseType(c.getCourseType());
            }
        }
        if (request.getInterestedCourseIds() != null) {
            Set<Course> resolved = new LinkedHashSet<>();
            for (UUID cid : request.getInterestedCourseIds()) {
                if (cid == null) continue;
                Course c = courseRepository.findById(cid).filter(x -> !x.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Course not found: " + cid));
                resolved.add(c);
            }
            record.setInterestedCourses(resolved);
        }
        if (request.getProgramIds() != null || request.getProgramId() != null) {
            Set<Program> resolvedProgs = new LinkedHashSet<>();
            if (request.getProgramIds() != null) {
                for (UUID pid : request.getProgramIds()) {
                    if (pid == null) continue;
                    Program p = programRepository.findById(pid).filter(x -> !x.isDeleted())
                            .orElseThrow(() -> new BadRequestException("Program not found: " + pid));
                    resolvedProgs.add(p);
                }
            }
            if (request.getProgramId() != null) {
                Program p = programRepository.findById(request.getProgramId()).filter(x -> !x.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Program not found: " + request.getProgramId()));
                resolvedProgs.add(p);
            }
            record.setPrograms(resolvedProgs);
            record.setProgram(resolvedProgs.isEmpty() ? null : resolvedProgs.iterator().next());
        }

        if (request.getSpecialization() != null) record.setSpecialization(trimOrNull(request.getSpecialization()));
        if (request.getSchool() != null) record.setSchool(trimOrNull(request.getSchool()));
        if (request.getStudentCategory() != null) record.setStudentCategory(trimOrNull(request.getStudentCategory()));
        if (request.getAcademicSession() != null) record.setAcademicSession(trimOrNull(request.getAcademicSession()));
        if (request.getAcademicYear() != null) record.setAcademicYear(trimOrNull(request.getAcademicYear()));
        if (request.getPassingYear() != null) record.setPassingYear(request.getPassingYear());
        if (request.getCurrentAcademicStatus() != null) record.setCurrentAcademicStatus(trimOrNull(request.getCurrentAcademicStatus()));

        if (request.getSourceId() != null || request.getCollectionSource() != null) {
            LeadSource matched = resolveOptionalOrValidatedActiveSource(request);
            if (matched != null) {
                record.setSource(matched);
                record.setCollectionSource(matched.getName());
            } else if (request.getCollectionSource() != null) {
                record.setCollectionSource(trimOrNull(request.getCollectionSource()));
            }
        }
        if (!applyBasicContactFields && request.getOriginalImportSource() != null) {
            record.setOriginalImportSource(trimOrNull(request.getOriginalImportSource()));
        }
        if (request.getCollectionCampaign() != null) record.setCollectionCampaign(trimOrNull(request.getCollectionCampaign()));
        if (request.getSourceRemarks() != null) record.setSourceRemarks(trimOrNull(request.getSourceRemarks()));
        if (request.getValidationRemarks() != null) record.setValidationRemarks(trimOrNull(request.getValidationRemarks()));
        if (request.getCommunityRemarks() != null) record.setCommunityRemarks(trimOrNull(request.getCommunityRemarks()));
        if (request.getRejectionReason() != null) record.setRejectionReason(trimOrNull(request.getRejectionReason()));
        if (request.getLastContactedAt() != null) record.setLastContactedAt(request.getLastContactedAt());
        if (request.getNextFollowUpDate() != null) record.setNextFollowUpDate(request.getNextFollowUpDate());
    }

    private PageResponseDTO<DataCenterRecordResponse> executePagedQuery(
            Specification<DataCenterRecord> spec,
            DataCenterStage stageView,
            int page,
            int size,
            String sortBy,
            String sortDir,
            Set<String> authorities) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSortBy = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : "createdAt";
        Sort.Direction dir = "ASC".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(dir, safeSortBy));

        Page<DataCenterRecord> pageResult = recordRepository.findAll(spec, pageable);
        List<DataCenterRecordResponse> content = pageResult.getContent().stream()
                .map(r -> fieldSecurityService.sanitizeResponse(
                        toResponse(r), stageView != null ? stageView : r.getCurrentStage(), authorities))
                .toList();
        return PageResponseDTO.of(content, pageResult);
    }

    private Specification<DataCenterRecord> buildBaseSpecification(
            LocalDate fromDate,
            LocalDate toDate,
            UUID batchId,
            UUID collectedByUserId,
            UUID validatedByUserId,
            UUID communityOwnerUserId,
            String collectionSource,
            UUID gradeId,
            UUID boardId,
            UUID streamId,
            UUID courseTypeId,
            UUID programId,
            String specialization,
            UUID assignedUserId,
            DataCenterStage stage,
            DataCenterValidationStatus validationStatus,
            String search) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));

            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), fromDate.atStartOfDay()));
            }
            if (toDate != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), toDate.plusDays(1).atStartOfDay()));
            }
            if (batchId != null) {
                predicates.add(cb.equal(root.get("importBatch").get("id"), batchId));
            }
            if (collectedByUserId != null) {
                predicates.add(cb.equal(root.get("collectedByUser").get("id"), collectedByUserId));
            }
            if (validatedByUserId != null) {
                predicates.add(cb.equal(root.get("validatedByUser").get("id"), validatedByUserId));
            }
            if (communityOwnerUserId != null) {
                predicates.add(cb.equal(root.get("communityOwnerUser").get("id"), communityOwnerUserId));
            }
            if (assignedUserId != null) {
                predicates.add(cb.equal(root.get("currentAssignedUser").get("id"), assignedUserId));
            }
            if (hasText(collectionSource)) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("collectionSource"), "")),
                        "%" + collectionSource.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (gradeId != null) {
                predicates.add(cb.equal(root.get("grade").get("id"), gradeId));
            }
            if (boardId != null) {
                predicates.add(cb.equal(root.get("board").get("id"), boardId));
            }
            if (streamId != null) {
                predicates.add(cb.equal(root.get("stream").get("id"), streamId));
            }
            if (courseTypeId != null) {
                predicates.add(cb.equal(root.get("courseType").get("id"), courseTypeId));
            }
            if (programId != null) {
                if (query != null) query.distinct(true);
                Join<DataCenterRecord, Program> progJoin = root.join("programs", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("program").get("id"), programId),
                        cb.equal(progJoin.get("id"), programId)));
            }
            if (hasText(specialization)) {
                predicates.add(cb.like(cb.lower(cb.coalesce(root.get("specialization"), "")),
                        "%" + specialization.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (stage != null) {
                predicates.add(cb.equal(root.get("currentStage"), stage));
            }
            if (validationStatus != null) {
                predicates.add(cb.equal(root.get("validationStatus"), validationStatus));
            }
            if (hasText(search)) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("recordCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("fullName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("studentPhone"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("normalizedPhone"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("city"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("state"), "")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public void recordStageHistory(
            DataCenterRecord record,
            DataCenterStage fromStage,
            DataCenterStage toStage,
            DataCenterValidationStatus fromVal,
            DataCenterValidationStatus toVal,
            DataCenterCommunityStatus fromCom,
            DataCenterCommunityStatus toCom,
            String reason,
            String remarks,
            User actor) {
        stageHistoryRepository.save(DataCenterStageHistory.builder()
                .record(record)
                .fromStage(fromStage)
                .toStage(toStage)
                .fromValidationStatus(fromVal)
                .toValidationStatus(toVal)
                .fromCommunityStatus(fromCom)
                .toCommunityStatus(toCom)
                .reason(reason)
                .remarks(remarks)
                .changedByUser(actor)
                .changedByUsername(actor != null ? actor.getUsername() : "SYSTEM")
                .changedAt(LocalDateTime.now())
                .build());
    }

    public void recordAudit(
            DataCenterRecord record,
            DataCenterAuditActionType actionType,
            User actor,
            String fieldChangesJson,
            String details) {
        auditHistoryRepository.save(DataCenterAuditHistory.builder()
                .record(record)
                .actionType(actionType)
                .actorUser(actor)
                .actorUsername(actor != null ? actor.getUsername() : "SYSTEM")
                .fieldChangesJson(fieldChangesJson)
                .details(details)
                .actionAt(LocalDateTime.now())
                .build());
    }

    public DataCenterRecordResponse toResponse(DataCenterRecord r) {
        return DataCenterRecordResponse.builder()
                .id(r.getId())
                .recordCode(r.getRecordCode())
                .fullName(r.getFullName())
                .studentPhone(r.getStudentPhone())
                .normalizedPhone(r.getNormalizedPhone())
                .originalCollectedPhone(r.getOriginalCollectedPhone())
                .phoneOwnershipType(r.getPhoneOwnershipType())
                .parentGuardianPhone(r.getParentGuardianPhone())
                .alternatePhoneNumber(r.getAlternatePhoneNumber())
                .email(r.getEmail())
                .city(r.getCity())
                .state(r.getState())
                .country(r.getCountry())
                .address(r.getAddress())
                .dateOfBirth(r.getDateOfBirth())
                .gender(r.getGender())
                .preferredStudyState(r.getPreferredStudyState())
                .preferredStudyCity(r.getPreferredStudyCity())
                .grade(r.getGrade() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getGrade().getId()).name(r.getGrade().getName()).code(r.getGrade().getCode()).build() : null)
                .board(r.getBoard() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getBoard().getId()).name(r.getBoard().getName()).code(r.getBoard().getCode()).build() : null)
                .stream(r.getStream() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getStream().getId()).name(r.getStream().getName()).code(r.getStream().getCode()).build() : null)
                .courseType(r.getCourseType() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getCourseType().getId()).name(r.getCourseType().getName()).build() : null)
                .course(r.getCourse() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getCourse().getId()).name(r.getCourse().getCourseName()).code(r.getCourse().getCourseCode()).build() : null)
                .interestedCourses(r.getInterestedCourses() != null ? r.getInterestedCourses().stream()
                        .map(c -> DataCenterRecordResponse.MasterRef.builder()
                                .id(c.getId()).name(c.getCourseName()).code(c.getCourseCode()).build())
                        .toList() : Collections.emptyList())
                .program(r.getProgram() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getProgram().getId()).name(r.getProgram().getName()).code(r.getProgram().getCode()).build() : null)
                .programs(r.getPrograms() != null ? r.getPrograms().stream()
                        .map(p -> DataCenterRecordResponse.MasterRef.builder()
                                .id(p.getId()).name(p.getName()).code(p.getCode()).build())
                        .toList() : Collections.emptyList())
                .specialization(r.getSpecialization())
                .school(r.getSchool())
                .studentCategory(r.getStudentCategory())
                .academicSession(r.getAcademicSession())
                .academicYear(r.getAcademicYear())
                .passingYear(r.getPassingYear())
                .currentAcademicStatus(r.getCurrentAcademicStatus())
                .source(r.getSource() != null ? DataCenterRecordResponse.MasterRef.builder()
                        .id(r.getSource().getId()).name(r.getSource().getName()).code(r.getSource().getCode()).build() : null)
                .collectionSource(r.getSource() != null ? r.getSource().getName() : r.getCollectionSource())
                .originalImportSource(r.getOriginalImportSource())
                .collectionCampaign(r.getCollectionCampaign())
                .sourceRemarks(r.getSourceRemarks())
                .importBatchId(r.getImportBatch() != null ? r.getImportBatch().getId() : null)
                .importBatchCode(r.getImportBatch() != null ? r.getImportBatch().getBatchCode() : null)
                .collectedByUser(toUserRef(r.getCollectedByUser()))
                .collectedAt(r.getCollectedAt())
                .validatedByUser(toUserRef(r.getValidatedByUser()))
                .validatedAt(r.getValidatedAt())
                .communityOwnerUser(toUserRef(r.getCommunityOwnerUser()))
                .communityUpdatedAt(r.getCommunityUpdatedAt())
                .currentAssignedUser(toUserRef(r.getCurrentAssignedUser()))
                .currentStage(r.getCurrentStage())
                .validationStatus(r.getValidationStatus())
                .communityStatus(r.getCommunityStatus())
                .rejectionReason(r.getRejectionReason())
                .validationRemarks(r.getValidationRemarks())
                .communityRemarks(r.getCommunityRemarks())
                .lastContactedAt(r.getLastContactedAt())
                .nextFollowUpDate(r.getNextFollowUpDate())
                .transferredToLead(r.isTransferredToLead())
                .transferredLeadId(r.getTransferredLeadId())
                .transferredLeadCode(r.getTransferredLeadCode())
                .transferredAt(r.getTransferredAt())
                .transferredByUser(toUserRef(r.getTransferredByUser()))
                .createdAt(r.getCreatedAt())
                .createdBy(r.getCreatedBy())
                .updatedAt(r.getUpdatedAt())
                .updatedBy(r.getUpdatedBy())
                .build();
    }

    private DataCenterRecordResponse.UserRef toUserRef(User u) {
        if (u == null) return null;
        String first = u.getFirstName() != null ? u.getFirstName().trim() : "";
        String last = u.getLastName() != null ? u.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return DataCenterRecordResponse.UserRef.builder()
                .id(u.getId())
                .name(!full.isEmpty() ? full : u.getUsername())
                .username(u.getUsername())
                .build();
    }

    private LeadSource resolveRequiredActiveSource(DataCenterRecordRequest request) throws BadRequestException {
        if (leadSourceRepository == null) {
            throw new BadRequestException("Source master repository is unavailable.");
        }
        LeadSource matched = resolveOptionalOrValidatedActiveSource(request);
        if (matched == null) {
            throw new BadRequestException("A valid active Source is required for Collected Data records.");
        }
        return matched;
    }

    private LeadSource resolveOptionalOrValidatedActiveSource(DataCenterRecordRequest request) throws BadRequestException {
        if (request == null || leadSourceRepository == null) {
            return null;
        }
        if (request.getSourceId() != null) {
            return leadSourceRepository.findById(request.getSourceId())
                    .filter(s -> !s.isDeleted() && s.isActive())
                    .orElseThrow(() -> new BadRequestException("Selected Source does not exist or is inactive: " + request.getSourceId()));
        }
        if (hasText(request.getCollectionSource())) {
            String raw = request.getCollectionSource().trim();
            return leadSourceRepository.findByNameIgnoreCaseAndIsDeletedFalse(raw)
                    .or(() -> leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse(raw))
                    .filter(LeadSource::isActive)
                    .orElseThrow(() -> new BadRequestException("Source '" + raw + "' does not match an active Source master."));
        }
        return null;
    }

    public String generateUniqueRecordCode() {
        return "DC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private String toJson(Object obj) {
        try {
            return OBJECT_MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private String trimOrNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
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
