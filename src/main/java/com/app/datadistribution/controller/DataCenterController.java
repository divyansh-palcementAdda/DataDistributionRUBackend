package com.app.datadistribution.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.datacenter.DataCenterAccessSummaryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterAssignmentRequest;
import com.app.datadistribution.dto.datacenter.DataCenterAuditHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterBulkImportResponse;
import com.app.datadistribution.dto.datacenter.DataCenterBulkUserPermissionOverrideRequest;
import com.app.datadistribution.dto.datacenter.DataCenterCommunityCompletionRequest;
import com.app.datadistribution.dto.datacenter.DataCenterDashboardStatsResponse;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionConfigRequest;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionConfigResponse;
import com.app.datadistribution.dto.datacenter.DataCenterDistributionLogResponse;
import com.app.datadistribution.dto.datacenter.DataCenterImportBatchResponse;
import com.app.datadistribution.dto.datacenter.DataCenterRecordRequest;
import com.app.datadistribution.dto.datacenter.DataCenterRecordResponse;
import com.app.datadistribution.dto.datacenter.DataCenterStageFieldConfigDTO;
import com.app.datadistribution.dto.datacenter.DataCenterStageHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterStageUsersSummaryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterStageUsersUpdateRequest;
import com.app.datadistribution.dto.datacenter.DataCenterTransferHistoryResponse;
import com.app.datadistribution.dto.datacenter.DataCenterTransferRequest;
import com.app.datadistribution.dto.datacenter.DataCenterTransferResponse;
import com.app.datadistribution.dto.datacenter.DataCenterUserAccessSummaryRow;
import com.app.datadistribution.dto.datacenter.DataCenterUserPermissionOverrideRequest;
import com.app.datadistribution.dto.datacenter.DataCenterValidationDecisionRequest;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.service.impl.DataCenterAccessService;
import com.app.datadistribution.service.impl.DataCenterBulkUploadServiceImpl;
import com.app.datadistribution.service.impl.DataCenterDistributionService;
import com.app.datadistribution.service.impl.DataCenterRecordServiceImpl;
import com.app.datadistribution.service.impl.DataCenterTransferServiceImpl;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/data-center")
@RequiredArgsConstructor
@Tag(name = "Data Center", description = "Three-stage student data collection, validation, community enrichment, and controlled Lead transfer")
public class DataCenterController {

    private final DataCenterAccessService accessService;
    private final DataCenterRecordServiceImpl recordService;
    private final DataCenterBulkUploadServiceImpl bulkUploadService;
    private final DataCenterTransferServiceImpl transferService;
    private final DataCenterDistributionService distributionService;

    @GetMapping("/sources")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_DASHBOARD_VIEW', 'DATA_CENTER_VIEW_COLLECTED', 'DATA_CENTER_CREATE_COLLECTED', 'DATA_CENTER_UPDATE_COLLECTED', 'DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_VIEW_VALIDATION_QUEUE', 'DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_TRANSFER_TO_LEADS', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List active canonical Sources for Data Center forms")
    public ResponseEntity<ApiResponse<List<DataCenterRecordResponse.MasterRef>>> getActiveSources()
            throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Active sources retrieved successfully",
                recordService.getActiveSourcesDropdown(),
                HttpStatus.OK.value()));
    }

    @GetMapping("/my-access")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get effective Data Center permissions, readable/writable fields, and stage configs for current user")
    public ResponseEntity<ApiResponse<DataCenterAccessSummaryResponse>> getMyAccessSummary()
            throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Data Center access summary retrieved successfully",
                accessService.getCurrentUserAccessSummary(),
                HttpStatus.OK.value()));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_DASHBOARD_VIEW', 'DATA_CENTER_VIEW_COLLECTION_STATS', 'DATA_CENTER_VIEW_VALIDATION_STATS', 'DATA_CENTER_VIEW_COMMUNITY_STATS', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get filtered Data Center stage statistics strictly scoped by caller permissions")
    public ResponseEntity<ApiResponse<DataCenterDashboardStatsResponse>> getDashboardStats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) UUID collectedByUserId,
            @RequestParam(required = false) UUID validatedByUserId,
            @RequestParam(required = false) UUID communityOwnerUserId,
            @RequestParam(required = false) String collectionSource,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId,
            @RequestParam(required = false) UUID courseTypeId,
            @RequestParam(required = false) UUID programId,
            @RequestParam(required = false) String specialization,
            @RequestParam(required = false) DataCenterStage stage,
            @RequestParam(required = false) DataCenterValidationStatus validationStatus) throws UnauthorizedException {

        DataCenterDashboardStatsResponse stats = recordService.getDashboardStats(
                fromDate, toDate, batchId, collectedByUserId, validatedByUserId, communityOwnerUserId,
                collectionSource, gradeId, boardId, streamId, courseTypeId, programId,
                specialization, stage, validationStatus);
        return ResponseEntity.ok(ApiResponse.success("Data Center dashboard stats retrieved successfully", stats, HttpStatus.OK.value()));
    }

    // ==================== STAGE 1: COLLECTED DATA ====================

    @GetMapping("/collected")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_COLLECTED', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List Collected-stage student records")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterRecordResponse>>> getCollectedRecords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId) throws UnauthorizedException {

        return ResponseEntity.ok(ApiResponse.success(
                "Collected records retrieved successfully",
                recordService.getCollectedRecords(page, size, sortBy, sortDir, search, batchId, fromDate, toDate, gradeId, boardId, streamId),
                HttpStatus.OK.value()));
    }

    @PostMapping("/collected")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_CREATE_COLLECTED', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Create a new student record in the Collected Data stage")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> createCollectedRecord(
            @Valid @RequestBody DataCenterRecordRequest request) throws BadRequestException, UnauthorizedException {
        DataCenterRecordResponse created = recordService.createCollectedRecord(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Collected student record created successfully", created, HttpStatus.CREATED.value()));
    }

    @PutMapping("/collected/{id}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_UPDATE_COLLECTED', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Update a Collected-stage student record")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> updateCollectedRecord(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterRecordRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Collected record updated successfully",
                recordService.updateCollectedRecord(id, request),
                HttpStatus.OK.value()));
    }

    // ==================== BULK UPLOAD ====================

    @GetMapping("/bulk-upload/template")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_CREATE_COLLECTED', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Download Data Center Collected Data Excel template")
    public ResponseEntity<byte[]> downloadBulkTemplate() {
        byte[] bytes = bulkUploadService.downloadTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=data-center-collection-template.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping(value = "/bulk-upload/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Validate and preview Data Center Excel import with duplicate detection")
    public ResponseEntity<ApiResponse<DataCenterBulkImportResponse>> previewBulkUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String mappingJson) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Excel file preview generated successfully",
                bulkUploadService.previewBulkUpload(file, mappingJson),
                HttpStatus.OK.value()));
    }

    @PostMapping(value = "/bulk-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Execute Data Center Collected Data bulk Excel import")
    public ResponseEntity<ApiResponse<DataCenterBulkImportResponse>> executeBulkUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String collectionSource,
            @RequestParam(required = false) String collectionCampaign,
            @RequestParam(required = false) String mappingJson) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Bulk upload processed successfully",
                bulkUploadService.executeBulkUpload(file, collectionSource, collectionCampaign, mappingJson),
                HttpStatus.OK.value()));
    }

    @GetMapping("/import-batches")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List Data Center bulk import batches")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterImportBatchResponse>>> getImportBatches(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Import batches retrieved successfully",
                bulkUploadService.getImportBatches(page, size),
                HttpStatus.OK.value()));
    }

    @GetMapping("/import-batches/{batchId}/errors")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_BULK_UPLOAD', 'DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Download CSV error & duplicate report for an import batch")
    public ResponseEntity<byte[]> exportBatchErrors(@PathVariable UUID batchId) throws UnauthorizedException {
        String csv = bulkUploadService.exportBatchErrorsCsv(batchId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=data-center-import-errors.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    // ==================== STAGE 2: VALIDATION ====================

    @GetMapping("/validation")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_VALIDATION_QUEUE', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List Validation queue and validation outcomes")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterRecordResponse>>> getValidationQueue(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) DataCenterValidationStatus validationStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId) throws UnauthorizedException {

        return ResponseEntity.ok(ApiResponse.success(
                "Validation queue retrieved successfully",
                recordService.getValidationQueue(page, size, sortBy, sortDir, search, batchId, validationStatus, fromDate, toDate, gradeId, boardId, streamId),
                HttpStatus.OK.value()));
    }

    @PutMapping("/validation/{id}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_UPDATE_VALIDATION_DATA', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Update student validation details without finalizing outcome")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> updateValidationRecord(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterRecordRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Validation details saved successfully",
                recordService.updateValidationRecord(id, request),
                HttpStatus.OK.value()));
    }

    @PostMapping("/validation/{id}/decision")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MARK_VALIDATED', 'DATA_CENTER_MARK_WRONG_NUMBER', 'DATA_CENTER_MARK_BAD', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Mark Validation outcome (VALIDATED -> moves to Community, WRONG_NUMBER, or BAD)")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> applyValidationOutcome(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterValidationDecisionRequest decision) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Validation outcome recorded successfully",
                recordService.applyValidationOutcome(id, decision),
                HttpStatus.OK.value()));
    }

    // ==================== STAGE 3: COMMUNITY ====================

    @GetMapping("/community")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List validated records eligible for Community enrichment and transfer")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterRecordResponse>>> getCommunityQueue(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DataCenterCommunityStatus communityStatus,
            @RequestParam(required = false) Boolean transferredToLead,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId,
            @RequestParam(required = false) UUID courseTypeId,
            @RequestParam(required = false) UUID programId) throws UnauthorizedException {

        return ResponseEntity.ok(ApiResponse.success(
                "Community queue retrieved successfully",
                recordService.getCommunityQueue(page, size, sortBy, sortDir, search, communityStatus, transferredToLead,
                        fromDate, toDate, gradeId, boardId, streamId, courseTypeId, programId),
                HttpStatus.OK.value()));
    }

    @PutMapping("/community/{id}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_UPDATE_COMMUNITY_DATA', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Enrich student information in Community stage")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> updateCommunityRecord(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterRecordRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Community enrichment updated successfully",
                recordService.updateCommunityRecord(id, request),
                HttpStatus.OK.value()));
    }

    @PostMapping("/community/{id}/complete")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MARK_COMMUNITY', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Mark record as Community Complete (ready for controlled Lead transfer)")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> markCommunityComplete(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) DataCenterCommunityCompletionRequest request)
            throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Record marked as Community Complete",
                recordService.markCommunityComplete(id, request),
                HttpStatus.OK.value()));
    }

    // ==================== RECORDS, DETAILS, ADMIN, HISTORIES, EXPORT ====================

    @GetMapping("/records")
    @PreAuthorize("hasAuthority('DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Admin view across all Data Center stages and statuses")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterRecordResponse>>> getAllRecords(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) DataCenterStage stage,
            @RequestParam(required = false) DataCenterValidationStatus validationStatus,
            @RequestParam(required = false) DataCenterCommunityStatus communityStatus,
            @RequestParam(required = false) UUID batchId,
            @RequestParam(required = false) UUID assignedUserId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId,
            @RequestParam(required = false) UUID courseTypeId,
            @RequestParam(required = false) UUID programId) throws UnauthorizedException {

        return ResponseEntity.ok(ApiResponse.success(
                "All Data Center records retrieved successfully",
                recordService.getAllRecords(page, size, sortBy, sortDir, search, stage, validationStatus, communityStatus,
                        batchId, assignedUserId, fromDate, toDate, gradeId, boardId, streamId, courseTypeId, programId),
                HttpStatus.OK.value()));
    }

    @GetMapping("/records/{id}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_COLLECTED', 'DATA_CENTER_VIEW_VALIDATION_QUEUE', 'DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get Data Center record details strictly enforcing stage and field-level permissions")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> getRecordById(@PathVariable UUID id)
            throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Data Center record retrieved successfully",
                recordService.getRecordById(id),
                HttpStatus.OK.value()));
    }

    @PostMapping("/records/{id}/assign")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_STAGE_ASSIGNMENTS', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Assign or reassign stage ownership for a Data Center record")
    public ResponseEntity<ApiResponse<DataCenterRecordResponse>> assignStageOwner(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterAssignmentRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Record assignment updated successfully",
                recordService.assignStageOwner(id, request),
                HttpStatus.OK.value()));
    }

    @GetMapping("/records/{id}/stage-history")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_COLLECTED', 'DATA_CENTER_VIEW_VALIDATION_QUEUE', 'DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get stage transition history for a record")
    public ResponseEntity<ApiResponse<List<DataCenterStageHistoryResponse>>> getStageHistory(@PathVariable UUID id)
            throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Stage history retrieved successfully",
                recordService.getStageHistory(id),
                HttpStatus.OK.value()));
    }

    @GetMapping("/records/{id}/audit-history")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_VALIDATION_QUEUE', 'DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get immutable audit history for a record")
    public ResponseEntity<ApiResponse<List<DataCenterAuditHistoryResponse>>> getAuditHistory(@PathVariable UUID id)
            throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Audit history retrieved successfully",
                recordService.getAuditHistory(id),
                HttpStatus.OK.value()));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_EXPORT', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Export authorized Data Center records as CSV honoring field-level read permissions")
    public ResponseEntity<byte[]> exportRecordsCsv(
            @RequestParam(required = false) DataCenterStage stage,
            @RequestParam(required = false) DataCenterValidationStatus validationStatus,
            @RequestParam(required = false) DataCenterCommunityStatus communityStatus,
            @RequestParam(required = false) String search) throws UnauthorizedException {
        String csv = recordService.exportRecordsCsv(stage, validationStatus, communityStatus, search);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=data-center-records.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    // ==================== CONTROLLED TRANSFER TO LEADS ====================

    @PostMapping("/records/{id}/transfer-to-leads")
    @PreAuthorize("hasAuthority('DATA_CENTER_TRANSFER_TO_LEADS')")
    @Operation(summary = "Transfer qualified Community record to canonical Leads CRM with transfer-time Lead Source")
    public ResponseEntity<ApiResponse<DataCenterTransferResponse>> transferToLeads(
            @PathVariable UUID id,
            @Valid @RequestBody DataCenterTransferRequest request) throws BadRequestException, UnauthorizedException {
        DataCenterTransferResponse response = transferService.transferToLeads(id, request);
        return ResponseEntity.ok(ApiResponse.success(response.getMessage(), response, HttpStatus.OK.value()));
    }

    @GetMapping("/records/{id}/transfer-history")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_TRANSFER_TO_LEADS', 'DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_COMMUNITY', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get Lead transfer history for a specific Data Center record")
    public ResponseEntity<ApiResponse<List<DataCenterTransferHistoryResponse>>> getRecordTransferHistory(
            @PathVariable UUID id) throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Record transfer history retrieved successfully",
                transferService.getTransferHistoryForRecord(id),
                HttpStatus.OK.value()));
    }

    @GetMapping("/transfer-history")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_TRANSFER_TO_LEADS', 'DATA_CENTER_VIEW_AUDIT', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List paginated Data Center -> Leads transfer history")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterTransferHistoryResponse>>> getAllTransferHistory(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Transfer history retrieved successfully",
                transferService.getAllTransferHistory(page, size),
                HttpStatus.OK.value()));
    }

    // ==================== ADMIN FIELD & PERMISSION CONFIGURATION ====================

    @GetMapping("/configuration/stage-fields")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS', 'DATA_CENTER_MANAGE_CONFIGURATION', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get Data Center stage field visibility/editability/mandatory configs")
    public ResponseEntity<ApiResponse<List<DataCenterStageFieldConfigDTO>>> getStageFieldConfigs(
            @RequestParam(required = false) DataCenterStage stage) throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Stage field configuration retrieved successfully",
                recordService.getStageFieldConfigs(stage),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration/stage-fields")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS', 'DATA_CENTER_MANAGE_CONFIGURATION')")
    @Operation(summary = "Update Data Center stage field visibility, editability, and mandatory configuration")
    public ResponseEntity<ApiResponse<List<DataCenterStageFieldConfigDTO>>> updateStageFieldConfigs(
            @Valid @RequestBody List<DataCenterStageFieldConfigDTO> configs)
            throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Stage field configuration updated successfully",
                recordService.updateStageFieldConfigs(configs),
                HttpStatus.OK.value()));
    }

    @GetMapping("/configuration/user-permissions/summary")
    @PreAuthorize("hasAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS')")
    @Operation(summary = "List all users with their Data Center permission grant status summary (ALL_GRANTED, PARTIALLY_GRANTED, NO_GRANTS)")
    public ResponseEntity<ApiResponse<List<DataCenterUserAccessSummaryRow>>> getAllUsersPermissionSummary() {
        return ResponseEntity.ok(ApiResponse.success(
                "Users Data Center permission summary retrieved successfully",
                accessService.getAllUsersPermissionSummary(),
                HttpStatus.OK.value()));
    }

    @GetMapping("/configuration/user-permissions/{userId}")
    @PreAuthorize("hasAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS')")
    @Operation(summary = "Get Data Center individual user permission overrides (GRANT / REVOKE)")
    public ResponseEntity<ApiResponse<List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem>>> getUserOverrides(
            @PathVariable UUID userId) {
        return ResponseEntity.ok(ApiResponse.success(
                "User permission overrides retrieved successfully",
                accessService.getUserPermissionOverrides(userId),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration/user-permissions")
    @PreAuthorize("hasAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS')")
    @Operation(summary = "Grant or revoke individual Data Center permissions for a specific user")
    public ResponseEntity<ApiResponse<List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem>>> updateUserOverrides(
            @Valid @RequestBody DataCenterUserPermissionOverrideRequest request) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "User permission overrides updated successfully",
                accessService.updateUserPermissionOverrides(request),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration/user-permissions/bulk")
    @PreAuthorize("hasAuthority('DATA_CENTER_MANAGE_FIELD_PERMISSIONS')")
    @Operation(summary = "Bulk grant/revoke/update Data Center permissions across multiple selected users")
    public ResponseEntity<ApiResponse<List<DataCenterUserAccessSummaryRow>>> updateBulkUserOverrides(
            @Valid @RequestBody DataCenterBulkUserPermissionOverrideRequest request) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Bulk user permission overrides updated successfully",
                accessService.updateBulkUserPermissionOverrides(request),
                HttpStatus.OK.value()));
    }

    // ==================== ROUND-ROBIN DISTRIBUTION, STAGE USERS & LOGS ====================

    @GetMapping("/configuration/distribution/{stage}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_DISTRIBUTION', 'DATA_CENTER_MANAGE_CONFIGURATION', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get stage round-robin distribution configuration and active participants")
    public ResponseEntity<ApiResponse<DataCenterDistributionConfigResponse>> getDistributionConfig(
            @PathVariable DataCenterStage stage) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Distribution configuration retrieved successfully",
                distributionService.getDistributionConfig(stage),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration/distribution/{stage}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_DISTRIBUTION', 'DATA_CENTER_MANAGE_CONFIGURATION')")
    @Operation(summary = "Update stage round-robin distribution configuration, workload limit, and participants")
    public ResponseEntity<ApiResponse<DataCenterDistributionConfigResponse>> updateDistributionConfig(
            @PathVariable DataCenterStage stage,
            @Valid @RequestBody DataCenterDistributionConfigRequest request)
            throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Distribution configuration updated successfully",
                distributionService.updateDistributionConfig(stage, request),
                HttpStatus.OK.value()));
    }

    @GetMapping("/configuration/stage-users/{stage}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_DISTRIBUTION', 'DATA_CENTER_MANAGE_FIELD_PERMISSIONS', 'DATA_CENTER_MANAGE_CONFIGURATION', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "Get assigned users and automatic permission bundle for a Data Center stage")
    public ResponseEntity<ApiResponse<DataCenterStageUsersSummaryResponse>> getStageUsersSummary(
            @PathVariable DataCenterStage stage) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Stage users retrieved successfully",
                distributionService.getStageUsersSummary(stage),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration/stage-users/{stage}")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_MANAGE_DISTRIBUTION', 'DATA_CENTER_MANAGE_FIELD_PERMISSIONS', 'DATA_CENTER_MANAGE_CONFIGURATION')")
    @Operation(summary = "Update stage users and automatically synchronize stage-specific Data Center permissions")
    public ResponseEntity<ApiResponse<DataCenterStageUsersSummaryResponse>> updateStageUsers(
            @PathVariable DataCenterStage stage,
            @Valid @RequestBody DataCenterStageUsersUpdateRequest request)
            throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Stage users and permissions synchronized successfully",
                distributionService.updateStageUsers(stage, request.getUserIds()),
                HttpStatus.OK.value()));
    }

    @GetMapping("/distribution-logs")
    @PreAuthorize("hasAnyAuthority('DATA_CENTER_VIEW_DISTRIBUTION_LOGS', 'DATA_CENTER_MANAGE_DISTRIBUTION', 'DATA_CENTER_MANAGE_CONFIGURATION', 'DATA_CENTER_VIEW_ALL')")
    @Operation(summary = "List Data Center round-robin distribution audit logs (Admin)")
    public ResponseEntity<ApiResponse<PageResponseDTO<DataCenterDistributionLogResponse>>> getDistributionLogs(
            @RequestParam(required = false) DataCenterStage stage,
            @RequestParam(required = false) UUID recordId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) throws UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Distribution logs retrieved successfully",
                distributionService.getDistributionLogs(stage, recordId, page, size),
                HttpStatus.OK.value()));
    }
}
