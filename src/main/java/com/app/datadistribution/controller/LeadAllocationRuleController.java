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

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.allocation.AllocationAttemptLogResponse;
import com.app.datadistribution.dto.allocation.AllocationEngineConfigResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleFilterOptionsResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleRequest;
import com.app.datadistribution.dto.allocation.AllocationRuleResponse;
import com.app.datadistribution.dto.allocation.UpdateAllocationEngineConfigRequest;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.service.interfaces.ILeadAllocationRuleService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/allocation-rules")
@RequiredArgsConstructor
@Tag(name = "Lead Auto-Allocation Rules Engine", description = "Manage dynamic lead allocation rules and inspect allocation failure/skip audit logs")
public class LeadAllocationRuleController {

    private final ILeadAllocationRuleService allocationRuleService;

    @GetMapping
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_VIEW')")
    @Operation(summary = "List lead allocation rules with pagination, sorting, and filtering")
    public ResponseEntity<ApiResponse<PageResponseDTO<AllocationRuleResponse>>> getRules(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "priority") String sortBy,
            @RequestParam(defaultValue = "ASC") String sortDir,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) AllocationTargetType targetType,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) UUID programId,
            @RequestParam(required = false) UUID leadSourceId,
            @RequestParam(required = false) UUID gradeId,
            @RequestParam(required = false) UUID courseTypeId,
            @RequestParam(required = false) UUID boardId,
            @RequestParam(required = false) UUID streamId) {

        PageResponseDTO<AllocationRuleResponse> result = allocationRuleService.getRules(
                page, size, sortBy, sortDir, search, enabled, targetType,
                courseId, programId, leadSourceId, gradeId, courseTypeId, boardId, streamId);
        return ResponseEntity.ok(ApiResponse.success("Allocation rules retrieved successfully", result, HttpStatus.OK.value()));
    }

    @GetMapping("/filter-options")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_VIEW') or hasAuthority('LEAD_ALLOCATION_RULE_CREATE') or hasAuthority('LEAD_ALLOCATION_RULE_UPDATE')")
    @Operation(summary = "Retrieve synchronized master options for rule conditions based on canonical Program, Course, and Course Type relationships")
    public ResponseEntity<ApiResponse<AllocationRuleFilterOptionsResponse>> getSynchronizedFilterOptions(
            @RequestParam(required = false) List<UUID> programIds,
            @RequestParam(required = false) List<UUID> courseIds,
            @RequestParam(required = false) List<UUID> courseTypeIds,
            @RequestParam(required = false) List<UUID> boardIds,
            @RequestParam(required = false) List<UUID> streamIds) {
        AllocationRuleFilterOptionsResponse options = allocationRuleService.getSynchronizedFilterOptions(
                programIds, courseIds, courseTypeIds, boardIds, streamIds);
        return ResponseEntity.ok(ApiResponse.success("Synchronized rule filter options retrieved successfully", options, HttpStatus.OK.value()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_VIEW')")
    @Operation(summary = "Get a specific lead allocation rule")
    public ResponseEntity<ApiResponse<AllocationRuleResponse>> getRuleById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Allocation rule retrieved successfully", allocationRuleService.getRuleById(id), HttpStatus.OK.value()));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_CREATE')")
    @Operation(summary = "Create a new lead allocation rule")
    public ResponseEntity<ApiResponse<AllocationRuleResponse>> createRule(@Valid @RequestBody AllocationRuleRequest request)
            throws BadRequestException {
        AllocationRuleResponse created = allocationRuleService.createRule(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Allocation rule created successfully", created, HttpStatus.CREATED.value()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_UPDATE')")
    @Operation(summary = "Update an existing lead allocation rule")
    public ResponseEntity<ApiResponse<AllocationRuleResponse>> updateRule(
            @PathVariable UUID id,
            @Valid @RequestBody AllocationRuleRequest request) throws BadRequestException {
        AllocationRuleResponse updated = allocationRuleService.updateRule(id, request);
        return ResponseEntity.ok(ApiResponse.success("Allocation rule updated successfully", updated, HttpStatus.OK.value()));
    }

    @PatchMapping("/{id}/toggle")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_ENABLE_DISABLE')")
    @Operation(summary = "Enable or disable a lead allocation rule")
    public ResponseEntity<ApiResponse<AllocationRuleResponse>> toggleRule(
            @PathVariable UUID id,
            @RequestParam boolean enabled) {
        AllocationRuleResponse updated = allocationRuleService.toggleRuleStatus(id, enabled);
        return ResponseEntity.ok(ApiResponse.success("Allocation rule status updated successfully", updated, HttpStatus.OK.value()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_RULE_DELETE')")
    @Operation(summary = "Soft delete a lead allocation rule")
    public ResponseEntity<ApiResponse<Void>> deleteRule(@PathVariable UUID id) {
        allocationRuleService.deleteRule(id);
        return ResponseEntity.ok(ApiResponse.success("Allocation rule deleted successfully", null, HttpStatus.OK.value()));
    }

    @GetMapping("/logs")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_LOG_VIEW')")
    @Operation(summary = "List lead allocation attempt and failure audit logs with pagination and filters")
    public ResponseEntity<ApiResponse<PageResponseDTO<AllocationAttemptLogResponse>>> getAttemptLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "attemptTime") String sortBy,
            @RequestParam(defaultValue = "DESC") String sortDir,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID leadId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID leadSourceId,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID ruleId,
            @RequestParam(required = false) AllocationAttemptStatus resultStatus,
            @RequestParam(required = false) AllocationFailureReason failureReason) {

        PageResponseDTO<AllocationAttemptLogResponse> result = allocationRuleService.getAttemptLogs(
                page, size, sortBy, sortDir, fromDate, toDate, leadId, search,
                leadSourceId, courseId, departmentId, userId, ruleId, resultStatus, failureReason);
        return ResponseEntity.ok(ApiResponse.success("Allocation attempt logs retrieved successfully", result, HttpStatus.OK.value()));
    }

    @GetMapping("/logs/export")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_LOG_EXPORT')")
    @Operation(summary = "Export lead allocation attempt logs as CSV")
    public ResponseEntity<byte[]> exportAttemptLogs(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) UUID leadId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID leadSourceId,
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) UUID ruleId,
            @RequestParam(required = false) AllocationAttemptStatus resultStatus,
            @RequestParam(required = false) AllocationFailureReason failureReason) {

        String csv = allocationRuleService.exportAttemptLogsCsv(
                fromDate, toDate, leadId, search, leadSourceId, courseId,
                departmentId, userId, ruleId, resultStatus, failureReason);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=lead-allocation-logs.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/configuration")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_CONFIGURATION_VIEW')")
    @Operation(summary = "Retrieve dynamic allocation rules engine configuration and active daily capacity limits")
    public ResponseEntity<ApiResponse<AllocationEngineConfigResponse>> getConfiguration() {
        return ResponseEntity.ok(ApiResponse.success(
                "Allocation engine configuration retrieved successfully",
                allocationRuleService.getConfiguration(),
                HttpStatus.OK.value()));
    }

    @PutMapping("/configuration")
    @PreAuthorize("hasAuthority('LEAD_ALLOCATION_CONFIGURATION_UPDATE')")
    @Operation(summary = "Update allocation rules engine configuration")
    public ResponseEntity<ApiResponse<AllocationEngineConfigResponse>> updateConfiguration(
            @Valid @RequestBody UpdateAllocationEngineConfigRequest request) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Allocation engine configuration updated successfully",
                allocationRuleService.updateConfiguration(request),
                HttpStatus.OK.value()));
    }
}
