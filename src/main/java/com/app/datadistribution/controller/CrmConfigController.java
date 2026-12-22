package com.app.datadistribution.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.dto.settings.CrmConfigResponse;
import com.app.datadistribution.dto.settings.UpdateCrmConfigRequest;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.service.interfaces.ICrmConfigService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/settings/crm-config")
@RequiredArgsConstructor
@Tag(name = "CRM Configuration", description = "Endpoints for managing dynamic CRM settings")
public class CrmConfigController {

    private final ICrmConfigService crmConfigService;

    @GetMapping
    @PreAuthorize("hasAuthority('SETTINGS_PROJECT_CONFIGURATION') or hasRole('ADMIN') or hasRole('SUPER_ADMIN')")
    @Operation(summary = "Retrieve dynamic CRM configuration")
    public ResponseEntity<ApiResponse<CrmConfigResponse>> getConfig() {
        return ResponseEntity.ok(
                ApiResponse.success("CRM configuration retrieved successfully", crmConfigService.getConfig(), HttpStatus.OK.value()));
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SETTINGS_PROJECT_CONFIGURATION') or hasRole('ADMIN') or hasRole('SUPER_ADMIN')")
    @Operation(summary = "Update dynamic CRM configuration")
    public ResponseEntity<ApiResponse<CrmConfigResponse>> updateConfig(@Valid @RequestBody UpdateCrmConfigRequest request)
            throws BadRequestException {
        CrmConfigResponse updated = crmConfigService.updateConfig(request);
        return ResponseEntity.ok(
                ApiResponse.success("CRM configuration updated successfully", updated, HttpStatus.OK.value()));
    }
}
