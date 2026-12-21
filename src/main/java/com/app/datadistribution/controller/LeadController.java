package com.app.datadistribution.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.common.PageRequestDTO;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawRequest;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawResponse;
import com.app.datadistribution.dto.lead.BulkLeadUploadResponse;
import com.app.datadistribution.dto.lead.LeadAssignmentHistoryResponse;
import com.app.datadistribution.dto.lead.LeadAssignmentRequest;
import com.app.datadistribution.dto.lead.LeadAvailedResponse;
import com.app.datadistribution.dto.lead.LeadDistributionRequest;
import com.app.datadistribution.dto.lead.LeadDistributionResponse;
import com.app.datadistribution.dto.lead.LeadFeedbackRequest;
import com.app.datadistribution.dto.lead.LeadFeedbackResponse;
import com.app.datadistribution.dto.lead.LeadFollowUpRequest;
import com.app.datadistribution.dto.lead.LeadFollowUpResponse;
import com.app.datadistribution.dto.lead.LeadPageResponse;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResetToRawRequest;
import com.app.datadistribution.dto.lead.LeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.dto.lead.LeadSourceStatsResponse;
import com.app.datadistribution.dto.lead.LeadStatusChangeRequest;
import com.app.datadistribution.dto.lead.LeadStatusHistoryPageResponse;
import com.app.datadistribution.dto.lead.LeadStatusHistoryResponse;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.service.interfaces.ICourseTemplateService;
import com.app.datadistribution.service.interfaces.ILeadAssignmentService;
import com.app.datadistribution.service.interfaces.ILeadBulkUploadService;
import com.app.datadistribution.service.interfaces.ILeadDistributionService;
import com.app.datadistribution.service.interfaces.ILeadFeedbackService;
import com.app.datadistribution.service.interfaces.ILeadFollowUpService;
import com.app.datadistribution.service.interfaces.ILeadResetService;
import com.app.datadistribution.service.interfaces.ILeadService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/leads")
@RequiredArgsConstructor
@Tag(name = "Lead Management", description = "Endpoints for managing customer leads and sales pipeline")
public class LeadController {

    private final ILeadService leadService;
    private final ILeadFeedbackService leadFeedbackService;
    private final ILeadFollowUpService leadFollowUpService;
    private final ILeadAssignmentService leadAssignmentService;
    private final ILeadDistributionService leadDistributionService;
    private final ICourseTemplateService courseTemplateService;
    private final ILeadBulkUploadService leadBulkUploadService;
    private final com.app.datadistribution.service.interfaces.ILeadActionEnforcementService leadActionEnforcementService;
    private final com.app.datadistribution.service.interfaces.ILeadDeduplicationService deduplicationService;
    private final ILeadResetService leadResetService;

    @PostMapping
    @PreAuthorize("hasAuthority('LEAD_CREATE')")
    @Operation(summary = "Create a new lead")
    public ResponseEntity<ApiResponse<LeadResponse>> create(@Valid @RequestBody LeadRequest request) throws BadRequestException, UnauthorizedException {
        LeadResponse response = leadService.create(request);
        boolean wasMatched = Boolean.TRUE.equals(response.getIsExistingLeadMatched())
                || "MATCHED".equalsIgnoreCase(response.getCreationOutcome());
        if (wasMatched) {
            String message = Boolean.TRUE.equals(response.getAutoAllocatedOnDuplicate())
                    ? "Existing lead matched (" + response.getLeadCode() + ") and automatically allocated to you."
                    : "Existing lead matched (" + response.getLeadCode() + "). Information and interests updated.";
            return ResponseEntity.status(HttpStatus.OK)
                    .body(ApiResponse.success(message, response, HttpStatus.OK.value()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Lead created successfully", response, HttpStatus.CREATED.value()));
    }

    @GetMapping("/duplicates/diagnostic")
    @PreAuthorize("hasAuthority('LEAD_READ') or hasRole('SUPER_ADMIN') or hasRole('ADMIN')")
    @Operation(summary = "Read-only diagnostic report of potential historical duplicate leads")
    public ResponseEntity<ApiResponse<java.util.List<com.app.datadistribution.dto.lead.LeadDuplicateDiagnosticDTO>>> getDuplicateDiagnostics() {
        java.util.List<com.app.datadistribution.dto.lead.LeadDuplicateDiagnosticDTO> report = deduplicationService.generateDuplicateDiagnostics();
        return ResponseEntity.ok(ApiResponse.success("Duplicate diagnostic report generated successfully", report, HttpStatus.OK.value()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_UPDATE') or hasAuthority('LEAD_READ')")
    @Operation(summary = "Update an existing lead")
    public ResponseEntity<ApiResponse<LeadResponse>> update(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadRequest request) throws BadRequestException, UnauthorizedException {
        LeadResponse response = leadService.update(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead updated successfully", response, HttpStatus.OK.value()));
    }

    @PatchMapping("/{id}/remarks")
    @PreAuthorize("hasAuthority('LEAD_UPDATE') or hasAuthority('LEAD_READ')")
    @Operation(summary = "Update lead remarks")
    public ResponseEntity<ApiResponse<LeadResponse>> updateRemarks(
            @PathVariable("id") UUID id,
            @RequestBody(required = false) Map<String, Object> body) throws BadRequestException, UnauthorizedException {
        String remarks = null;
        if (body != null) {
            Object val = body.get("remarks");
            if (val == null) val = body.get("remark");
            if (val != null) remarks = val.toString();
        }
        LeadResponse response = leadService.updateRemarks(id, remarks);
        return ResponseEntity.ok(ApiResponse.success("Lead remarks updated successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get lead details by ID")
    public ResponseEntity<ApiResponse<LeadResponse>> getById(@PathVariable("id") UUID id) throws UnauthorizedException, BadRequestException {
        LeadResponse response = leadService.getById(id);
        return ResponseEntity.ok(ApiResponse.success("Lead fetched successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/action-enforcement")
    @PreAuthorize("hasAuthority('LEAD_READ') or hasAuthority('LEAD_MANDATORY_ACTION_VIEW')")
    @Operation(summary = "Get mandatory lead action enforcement state")
    public ResponseEntity<ApiResponse<com.app.datadistribution.dto.lead.LeadActionEnforcementDTO>> getActionEnforcement(
            @PathVariable("id") UUID id) throws UnauthorizedException, BadRequestException {
        com.app.datadistribution.dto.lead.LeadActionEnforcementDTO response = leadActionEnforcementService.checkActionEnforcement(id);
        return ResponseEntity.ok(ApiResponse.success("Lead action enforcement state fetched successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get all leads with pagination, search, and comprehensive dynamic filters")
    public ResponseEntity<ApiResponse<LeadPageResponse>> getAllLeads(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDirection", defaultValue = "ASC") String sortDirection,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "sourceId", required = false) UUID sourceId,
            @RequestParam(value = "leadSourceId", required = false) UUID leadSourceId,
            @RequestParam(value = "leadSourceIds", required = false) List<UUID> leadSourceIds,
            @RequestParam(value = "courseId", required = false) UUID courseId,
            @RequestParam(value = "courseIds", required = false) List<UUID> courseIds,
            @RequestParam(value = "interestedCourseIds", required = false) List<UUID> interestedCourseIds,
            @RequestParam(value = "registeredCourseId", required = false) UUID registeredCourseId,
            @RequestParam(value = "courseTypeId", required = false) UUID courseTypeId,
            @RequestParam(value = "courseTypeIds", required = false) List<UUID> courseTypeIds,
            @RequestParam(value = "withoutCourse", required = false) Boolean withoutCourse,
            @RequestParam(value = "withoutCourseType", required = false) Boolean withoutCourseType,
            @RequestParam(value = "withoutProgram", required = false) Boolean withoutProgram,
            @RequestParam(value = "withoutGrade", required = false) Boolean withoutGrade,
            @RequestParam(value = "withoutBoard", required = false) Boolean withoutBoard,
            @RequestParam(value = "withoutStream", required = false) Boolean withoutStream,
            @RequestParam(value = "unmapped", required = false) Boolean unmapped,
            @RequestParam(value = "registrationStatus", required = false) com.app.datadistribution.enums.RegistrationStatus registrationStatus,
            @RequestParam(value = "statusId", required = false) UUID statusId,
            @RequestParam(value = "statusIds", required = false) List<UUID> statusIds,
            @RequestParam(value = "boardId", required = false) UUID boardId,
            @RequestParam(value = "boardIds", required = false) List<UUID> boardIds,
            @RequestParam(value = "streamId", required = false) UUID streamId,
            @RequestParam(value = "streamIds", required = false) List<UUID> streamIds,
            @RequestParam(value = "gradeId", required = false) UUID gradeId,
            @RequestParam(value = "gradeIds", required = false) List<UUID> gradeIds,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "departmentIds", required = false) List<UUID> departmentIds,
            @RequestParam(value = "assignedUserId", required = false) UUID assignedUserId,
            @RequestParam(value = "assignedUserIds", required = false) List<UUID> assignedUserIds,
            @RequestParam(value = "allotted", required = false) Boolean allotted,
            @RequestParam(value = "unallotted", required = false) Boolean unallotted,
            @RequestParam(value = "multiSource", required = false) Boolean multiSource,
            @RequestParam(value = "availed", required = false) Boolean availed,
            @RequestParam(value = "isAvailed", required = false) Boolean isAvailed,
            @RequestParam(value = "availedByUserId", required = false) UUID availedByUserId,
            @RequestParam(value = "availedByUserIds", required = false) List<UUID> availedByUserIds,
            @RequestParam(value = "availedFrom", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate availedFrom,
            @RequestParam(value = "availedTo", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate availedTo,
            @RequestParam(value = "startDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate endDate,
            @RequestParam(value = "fromDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate fromDate,
            @RequestParam(value = "toDate", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate toDate,
            @RequestParam(value = "updatedFrom", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate updatedFrom,
            @RequestParam(value = "updatedTo", required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate updatedTo,
            @RequestParam(value = "leadStatusHistoryId", required = false) UUID leadStatusHistoryId,
            @RequestParam(value = "leadStatusHistoryIds", required = false) List<UUID> leadStatusHistoryIds,
            @RequestParam(value = "leadStatusHistory", required = false) String leadStatusHistory) throws UnauthorizedException, BadRequestException {

        List<UUID> sourceIdsToFilter = leadSourceIds;
        if ((sourceIdsToFilter == null || sourceIdsToFilter.isEmpty())) {
            if (leadSourceId != null) {
                sourceIdsToFilter = List.of(leadSourceId);
            } else if (sourceId != null) {
                sourceIdsToFilter = List.of(sourceId);
            }
        }

        UUID effectiveCourseId = courseId;
        if (effectiveCourseId == null && courseIds != null && !courseIds.isEmpty()) {
            effectiveCourseId = courseIds.get(0);
        }

        Boolean effectiveAllotted = allotted;
        if (effectiveAllotted == null && Boolean.TRUE.equals(unallotted)) {
            effectiveAllotted = false;
        }

        List<UUID> deptIdsToFilter = departmentIds;
        if ((deptIdsToFilter == null || deptIdsToFilter.isEmpty()) && departmentId != null) {
            deptIdsToFilter = List.of(departmentId);
        }

        List<UUID> assignedUsersToFilter = assignedUserIds;
        if ((assignedUsersToFilter == null || assignedUsersToFilter.isEmpty()) && assignedUserId != null) {
            assignedUsersToFilter = List.of(assignedUserId);
        }

        Boolean effectiveAvailed = isAvailed != null ? isAvailed : availed;
        java.time.LocalDate effectiveStartDate = startDate != null ? startDate : fromDate;
        java.time.LocalDate effectiveEndDate = endDate != null ? endDate : toDate;

        PageRequestDTO pageRequest = PageRequestDTO.builder()
                .page(page)
                .size(size)
                .sortBy(sortBy)
                .sortDirection(sortDirection)
                .search(search)
                .build();

        LeadPageResponse response = leadService.getAllLeads(
                pageRequest,
                sourceIdsToFilter,
                effectiveCourseId,
                interestedCourseIds,
                registeredCourseId,
                courseTypeId,
                courseTypeIds,
                withoutCourse,
                withoutCourseType,
                withoutProgram,
                withoutGrade,
                withoutBoard,
                withoutStream,
                unmapped,
                registrationStatus,
                statusId,
                statusIds,
                boardId,
                boardIds,
                streamId,
                streamIds,
                gradeId,
                gradeIds,
                deptIdsToFilter,
                assignedUsersToFilter,
                effectiveAllotted,
                multiSource,
                effectiveAvailed,
                availedByUserId,
                availedByUserIds,
                availedFrom,
                availedTo,
                effectiveStartDate,
                effectiveEndDate,
                updatedFrom,
                updatedTo,
                leadStatusHistoryId,
                leadStatusHistoryIds,
                leadStatusHistory
        );
        return ResponseEntity.ok(ApiResponse.success("Leads retrieved successfully", response, HttpStatus.OK.value()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_DELETE')")
    @Operation(summary = "Soft delete a lead")
    public ResponseEntity<ApiResponse<Void>> deleteLead(@PathVariable("id") UUID id) throws UnauthorizedException, BadRequestException {
        leadService.deleteLead(id);
        return ResponseEntity.ok(ApiResponse.success("Lead deleted successfully", null, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/change-status")
    @PreAuthorize("hasAuthority('LEAD_STATUS_CHANGE')")
    @Operation(summary = "Change status of a lead")
    public ResponseEntity<ApiResponse<LeadResponse>> changeStatus(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadStatusChangeRequest request) throws BadRequestException, UnauthorizedException {
        LeadResponse response = leadService.changeStatus(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead status changed successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/reset-to-raw")
    @PreAuthorize("hasAuthority('LEAD_RESET_TO_RAW')")
    @Operation(summary = "Reset an eligible lead (NOT_INTERESTED, BAD, FINALLY_NOT_CONNECTED) back to RAW with history control")
    public ResponseEntity<ApiResponse<LeadResetToRawResponse>> resetLeadToRaw(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadResetToRawRequest request) throws BadRequestException, UnauthorizedException {
        LeadResetToRawResponse response = leadResetService.resetLeadToRaw(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead reset to RAW successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/bulk-reset-to-raw")
    @PreAuthorize("hasAuthority('LEAD_RESET_TO_RAW')")
    @Operation(summary = "Bulk reset eligible leads back to RAW with history control and per-lead results")
    public ResponseEntity<ApiResponse<BulkLeadResetToRawResponse>> bulkResetLeadsToRaw(
            @Valid @RequestBody BulkLeadResetToRawRequest request) throws BadRequestException, UnauthorizedException {
        BulkLeadResetToRawResponse response = leadResetService.bulkResetLeadsToRaw(request);
        String msg = String.format("Bulk reset completed: %d succeeded, %d skipped, %d failed",
                response.getSuccessfulCount(), response.getSkippedCount(), response.getFailedCount());
        return ResponseEntity.ok(ApiResponse.success(msg, response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/manual-approve-registration")
    @PreAuthorize("hasAuthority('LEAD_UPDATE') or hasAuthority('LEAD_STATUS_CHANGE')")
    @Operation(summary = "Manually approve lead registration by Admin without CMS verification")
    public ResponseEntity<ApiResponse<LeadResponse>> manualApproveRegistration(
            @PathVariable("id") UUID id,
            @Valid @RequestBody com.app.datadistribution.dto.lead.ManualRegistrationApprovalRequest request) throws BadRequestException, UnauthorizedException {
        LeadResponse response = leadService.manualApproveRegistration(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead registration manually approved successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/retry-cms-verification")
    @PreAuthorize("hasAuthority('LEAD_STATUS_CHANGE') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Retry CMS student verification for a lead")
    public ResponseEntity<ApiResponse<LeadResponse>> retryCmsVerification(
            @PathVariable("id") UUID id) throws BadRequestException, UnauthorizedException {
        LeadResponse response = leadService.retryCmsVerification(id);
        return ResponseEntity.ok(ApiResponse.success("CMS verification retried successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/avail")
    @PreAuthorize("hasAuthority('LEAD_AVAIL') or hasAuthority('LEAD_UPDATE') or hasAuthority('LEAD_READ')")
    @Operation(summary = "Mark lead as availed by the currently assigned user")
    public ResponseEntity<ApiResponse<LeadAvailedResponse>> markLeadAsAvailed(@PathVariable("id") UUID id) throws UnauthorizedException, BadRequestException {
        LeadAvailedResponse response = leadService.markLeadAsAvailed(id);
        return ResponseEntity.ok(ApiResponse.success("Lead marked as availed successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/feedback")
    @PreAuthorize("hasAuthority('LEAD_FEEDBACK_CREATE')")
    @Operation(summary = "Add feedback to a lead")
    public ResponseEntity<ApiResponse<LeadFeedbackResponse>> addFeedback(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadFeedbackRequest request) throws UnauthorizedException, BadRequestException {
        LeadFeedbackResponse response = leadFeedbackService.addFeedback(id, request);
        return ResponseEntity.ok(ApiResponse.success("Feedback added successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/feedbacks")
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get feedback history for a lead")
    public ResponseEntity<ApiResponse<List<LeadFeedbackResponse>>> getFeedbacks(@PathVariable("id") UUID id) throws UnauthorizedException {
        List<LeadFeedbackResponse> response = leadFeedbackService.getFeedbacksByLeadId(id);
        return ResponseEntity.ok(ApiResponse.success("Lead feedbacks fetched successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/followups")
    @PreAuthorize("hasAuthority('LEAD_FOLLOWUP_CREATE')")
    @Operation(summary = "Schedule a follow-up for a lead")
    public ResponseEntity<ApiResponse<LeadFollowUpResponse>> createFollowUp(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadFollowUpRequest request) throws UnauthorizedException, BadRequestException {
        LeadFollowUpResponse response = leadFollowUpService.createFollowUp(id, request);
        return ResponseEntity.ok(ApiResponse.success("Follow-up scheduled successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/followups")
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get follow-ups for a lead")
    public ResponseEntity<ApiResponse<List<LeadFollowUpResponse>>> getFollowUps(@PathVariable("id") UUID id) throws UnauthorizedException {
        List<LeadFollowUpResponse> response = leadFollowUpService.getFollowUpsByLeadId(id);
        return ResponseEntity.ok(ApiResponse.success("Lead follow-ups fetched successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/followups/{followUpId}/complete")
    @PreAuthorize("hasAuthority('LEAD_FOLLOWUP_CREATE')")
    @Operation(summary = "Mark a follow-up as completed")
    public ResponseEntity<ApiResponse<LeadFollowUpResponse>> completeFollowUp(
            @PathVariable("followUpId") UUID followUpId,
            @RequestBody(required = false) com.app.datadistribution.dto.lead.CompleteFollowUpRequest request,
            @RequestParam(value = "remarks", required = false) String remarks) throws UnauthorizedException, BadRequestException {
        String feedback = (request != null && request.getRemarks() != null) ? request.getRemarks() : remarks;
        LeadFollowUpResponse response = leadFollowUpService.completeFollowUp(followUpId, feedback);
        return ResponseEntity.ok(ApiResponse.success("Follow-up marked completed successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/followups/{followUpId}/cancel")
    @PreAuthorize("hasAuthority('LEAD_FOLLOWUP_CREATE')")
    @Operation(summary = "Mark a follow-up as cancelled")
    public ResponseEntity<ApiResponse<LeadFollowUpResponse>> cancelFollowUp(
            @PathVariable("followUpId") UUID followUpId,
            @RequestBody(required = false) com.app.datadistribution.dto.lead.CancelFollowUpRequest request,
            @RequestParam(value = "remarks", required = false) String remarks) throws UnauthorizedException, BadRequestException {
        String feedback = (request != null && request.getRemarks() != null) ? request.getRemarks() : remarks;
        LeadFollowUpResponse response = leadFollowUpService.cancelFollowUp(followUpId, feedback);
        return ResponseEntity.ok(ApiResponse.success("Follow-up marked cancelled successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/assign")
    @PreAuthorize("hasAuthority('LEAD_ASSIGN')")
    @Operation(summary = "Assign/reassign a lead to a user")
    public ResponseEntity<ApiResponse<LeadResponse>> assignLead(
            @PathVariable("id") UUID id,
            @Valid @RequestBody LeadAssignmentRequest request) throws UnauthorizedException, BadRequestException {
        LeadResponse response = leadAssignmentService.assignLead(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead assigned successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/assignment-history")
    @PreAuthorize("hasAuthority('LEAD_HISTORY_READ')")
    @Operation(summary = "Get assignment history for a lead")
    public ResponseEntity<ApiResponse<List<LeadAssignmentHistoryResponse>>> getAssignmentHistory(@PathVariable("id") UUID id) throws UnauthorizedException {
        List<LeadAssignmentHistoryResponse> response = leadAssignmentService.getAssignmentHistoryByLeadId(id);
        return ResponseEntity.ok(ApiResponse.success("Lead assignment history fetched successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/distribute/preview")
    @PreAuthorize("hasAuthority('LEAD_DISTRIBUTE') or hasAuthority('LEAD_DISTRIBUTION_PREVIEW') or hasAuthority('LEAD_ASSIGN')")
    @Operation(summary = "Preview manual lead distribution calculation and user capacity limits")
    public ResponseEntity<ApiResponse<LeadDistributionResponse>> previewLeadDistribution(
            @Valid @RequestBody LeadDistributionRequest request) throws BadRequestException, UnauthorizedException {
        LeadDistributionResponse response = leadDistributionService.previewDistribution(request);
        return ResponseEntity.ok(ApiResponse.success("Lead distribution preview calculated successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/distribute")
    @PreAuthorize("hasAuthority('LEAD_DISTRIBUTE') or hasAuthority('LEAD_ASSIGN')")
    @Operation(summary = "Execute manual rule-based lead distribution among selected users")
    public ResponseEntity<ApiResponse<LeadDistributionResponse>> distributeLeads(
            @Valid @RequestBody LeadDistributionRequest request) throws BadRequestException, UnauthorizedException {
        LeadDistributionResponse response = leadDistributionService.distributeLeads(request);
        return ResponseEntity.ok(ApiResponse.success("Leads distributed successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/status-history")
    @PreAuthorize("hasAuthority('LEAD_STATUS_HISTORY_VIEW') or hasAuthority('LEAD_HISTORY_READ') or hasAuthority('LEAD_READ')")
    @Operation(summary = "Get status history for a lead with optional pagination and sorting")
    public ResponseEntity<?> getStatusHistory(
            @PathVariable("id") UUID id,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false) Integer size,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDirection", defaultValue = "DESC") String sortDirection) throws UnauthorizedException, BadRequestException {
        if (page != null && size != null) {
            PageRequestDTO pageRequest = PageRequestDTO.builder()
                    .page(page)
                    .size(size)
                    .sortBy(sortBy)
                    .sortDirection(sortDirection)
                    .build();
            LeadStatusHistoryPageResponse response = leadService.getStatusHistoryByLeadId(id, pageRequest);
            return ResponseEntity.ok(ApiResponse.success("Lead status history fetched successfully", response, HttpStatus.OK.value()));
        }
        List<LeadStatusHistoryResponse> response = leadService.getStatusHistoryByLeadId(id);
        return ResponseEntity.ok(ApiResponse.success("Lead status history fetched successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/stats/source-wise")
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get lead stats source-wise")
    public ResponseEntity<ApiResponse<List<LeadSourceStatsResponse>>> getSourceWiseStats() throws UnauthorizedException, BadRequestException {
        List<LeadSourceStatsResponse> response = leadService.getSourceWiseStats();
        return ResponseEntity.ok(ApiResponse.success("Source-wise lead statistics retrieved successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/stats/status-wise")
    @PreAuthorize("hasAuthority('LEAD_READ')")
    @Operation(summary = "Get lead stats status-wise")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getStatusWiseStats() throws UnauthorizedException, BadRequestException {
        Map<String, Long> response = leadService.getStatusWiseStats();
        return ResponseEntity.ok(ApiResponse.success("Status-wise lead statistics retrieved successfully", response, HttpStatus.OK.value()));
    }

    @PutMapping("/{id}/courses")
    @PreAuthorize("hasAuthority('LEAD_INTERESTED_COURSE_UPDATE') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Update all assigned/interested courses for a lead")
    public ResponseEntity<ApiResponse<LeadResponse>> updateLeadCourses(
            @PathVariable("id") UUID id,
            @Valid @RequestBody com.app.datadistribution.dto.lead.LeadCoursesUpdateRequest request) throws UnauthorizedException, BadRequestException {
        LeadResponse response = leadService.updateLeadCourses(id, request);
        return ResponseEntity.ok(ApiResponse.success("Lead courses updated successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/interested-courses")
    @PreAuthorize("hasAuthority('LEAD_INTERESTED_COURSE_UPDATE') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Add interested courses to a lead")
    public ResponseEntity<ApiResponse<LeadResponse>> addInterestedCourses(
            @PathVariable("id") UUID id,
            @RequestBody Map<String, List<UUID>> requestBody) throws UnauthorizedException, BadRequestException {
        List<UUID> courseIds = requestBody != null ? requestBody.get("courseIds") : null;
        LeadResponse response = leadService.addInterestedCourses(id, courseIds);
        return ResponseEntity.ok(ApiResponse.success("Interested courses added to lead successfully", response, HttpStatus.OK.value()));
    }

    @DeleteMapping("/{id}/interested-courses/{courseId}")
    @PreAuthorize("hasAuthority('LEAD_INTERESTED_COURSE_UPDATE') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Remove an interested course from a lead")
    public ResponseEntity<ApiResponse<LeadResponse>> removeInterestedCourse(
            @PathVariable("id") UUID id,
            @PathVariable("courseId") UUID courseId) throws UnauthorizedException, BadRequestException {
        LeadResponse response = leadService.removeInterestedCourse(id, courseId);
        return ResponseEntity.ok(ApiResponse.success("Interested course removed from lead successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/register-course/{courseId}")
    @PreAuthorize("hasAuthority('LEAD_REGISTERED_COURSE_UPDATE') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Register lead in a specific course")
    public ResponseEntity<ApiResponse<LeadResponse>> registerCourse(
            @PathVariable("id") UUID id,
            @PathVariable("courseId") UUID courseId) throws UnauthorizedException, BadRequestException {
        LeadResponse response = leadService.registerCourse(id, courseId);
        return ResponseEntity.ok(ApiResponse.success("Lead registered in course successfully", response, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}/course-templates")
    @PreAuthorize("hasAuthority('COURSE_TEMPLATE_VIEW') or hasAuthority('LEAD_READ')")
    @Operation(summary = "Get course templates applicable for a lead")
    public ResponseEntity<ApiResponse<List<com.app.datadistribution.dto.coursetemplate.CourseTemplateResponseDTO>>> getCourseTemplatesForLead(@PathVariable("id") UUID id) throws UnauthorizedException {
        List<com.app.datadistribution.dto.coursetemplate.CourseTemplateResponseDTO> response = courseTemplateService.getTemplatesForLead(id);
        return ResponseEntity.ok(ApiResponse.success("Applicable course templates retrieved successfully", response, HttpStatus.OK.value()));
    }

    @PostMapping("/{id}/send-template/{templateId}")
    @PreAuthorize("hasAuthority('COURSE_TEMPLATE_SEND') or hasAuthority('LEAD_UPDATE')")
    @Operation(summary = "Send a course template to a lead")
    public ResponseEntity<ApiResponse<Void>> sendTemplateToLead(
            @PathVariable("id") UUID id,
            @PathVariable("templateId") UUID templateId) throws UnauthorizedException, BadRequestException {
        courseTemplateService.sendTemplateToLead(id, templateId);
        return ResponseEntity.ok(ApiResponse.success("Course template sent to lead successfully", null, HttpStatus.OK.value()));
    }

    @PostMapping(value = "/bulk-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('LEAD_BULK_UPLOAD') or hasAuthority('LEAD_CREATE')")
    @Operation(summary = "Bulk upload leads from an Excel file with selected master-data mappings")
    public ResponseEntity<ApiResponse<BulkLeadUploadResponse>> bulkUpload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "programId", required = false) UUID programId,
            @RequestParam(value = "courseTypeId", required = false) UUID courseTypeId,
            @RequestParam(value = "streamId", required = false) UUID streamId,
            @RequestParam(value = "gradeId", required = false) UUID gradeId,
            @RequestParam(value = "boardId", required = false) UUID boardId,
            @RequestParam(value = "leadSourceId", required = false) UUID leadSourceId,
            @RequestParam(value = "leadSourceIds", required = false) List<UUID> leadSourceIds,
            @RequestParam(value = "statusId", required = false) UUID statusId,
            @RequestParam(value = "departmentId", required = false) UUID departmentId,
            @RequestParam(value = "assignedToUserId", required = false) UUID assignedToUserId,
            @RequestParam(value = "mapping", required = false) String mapping) throws BadRequestException, UnauthorizedException {

        BulkLeadUploadResponse response = leadBulkUploadService.bulkUploadLeads(
                file, programId, courseTypeId, streamId, gradeId, boardId, leadSourceId, leadSourceIds, statusId, departmentId, assignedToUserId, mapping
        );

        if (response.getSuccessCount() == 0) {
            String errorMsg = "No leads were created. ";
            if (response.getTotalRows() == 0) {
                errorMsg += "The uploaded file contains no data rows.";
            } else if (response.getDuplicateCount() > 0 && response.getFailedCount() == 0) {
                errorMsg += "All " + response.getDuplicateCount() + " lead(s) in the file already exist in the system (duplicate phone numbers).";
            } else if (response.getFailedCount() > 0 && response.getDuplicateCount() == 0) {
                String firstReason = (response.getFailedRows() != null && !response.getFailedRows().isEmpty())
                        ? response.getFailedRows().get(0).getReason()
                        : "validation errors";
                errorMsg += response.getFailedCount() + " row(s) failed validation (e.g. " + firstReason + ").";
            } else {
                errorMsg += response.getFailedCount() + " row(s) failed validation and " + response.getDuplicateCount() + " duplicate(s) were found.";
            }
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.<BulkLeadUploadResponse>builder()
                            .success(false)
                            .message(errorMsg)
                            .data(response)
                            .status(HttpStatus.BAD_REQUEST.value())
                            .build());
        }

        if (response.getFailedCount() > 0 || response.getDuplicateCount() > 0) {
            String partialMsg = "Lead bulk upload partially processed. " + response.getSuccessCount() + " lead(s) created, "
                    + response.getDuplicateCount() + " duplicate(s) skipped, "
                    + response.getFailedCount() + " row(s) failed validation.";
            return ResponseEntity.ok(ApiResponse.success(partialMsg, response, HttpStatus.OK.value()));
        }

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Lead bulk upload processed successfully. " + response.getSuccessCount() + " lead(s) created.", response, HttpStatus.CREATED.value()));
    }

    @GetMapping("/bulk-upload/template")
    @PreAuthorize("hasAuthority('LEAD_BULK_UPLOAD_TEMPLATE_DOWNLOAD') or hasAuthority('LEAD_BULK_UPLOAD') or hasAuthority('LEAD_CREATE') or hasAuthority('LEAD_READ')")
    @Operation(
            summary = "Download standard Excel template for bulk lead upload",
            description = "Generates and downloads the official 2-sheet Lead Bulk Upload Excel (.xlsx) template. "
                    + "Sheet 1 ('Lead Upload') contains styled, frozen column headers. Sheet 2 ('Instructions') contains column definitions, "
                    + "field requirement rules, validation formats, duplicate detection policies, and UI-selected master data guidance."
    )
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            description = "Excel template generated successfully",
            content = @io.swagger.v3.oas.annotations.media.Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    )
    public ResponseEntity<byte[]> downloadBulkUploadTemplate() {
        byte[] templateBytes = leadBulkUploadService.downloadTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        headers.setContentDispositionFormData("attachment", "lead-bulk-upload-template.xlsx");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        return new ResponseEntity<>(templateBytes, headers, HttpStatus.OK);
    }
}
