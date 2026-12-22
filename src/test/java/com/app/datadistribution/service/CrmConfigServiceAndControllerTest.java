package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.controller.CrmConfigController;
import com.app.datadistribution.dto.settings.CrmConfigResponse;
import com.app.datadistribution.dto.settings.UpdateCrmConfigRequest;
import com.app.datadistribution.entity.CrmSetting;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.repository.CrmSettingRepository;
import com.app.datadistribution.service.impl.CrmConfigServiceImpl;
import com.app.datadistribution.service.interfaces.ICrmConfigService;

@ExtendWith(MockitoExtension.class)
class CrmConfigServiceAndControllerTest {

    @Mock
    private CrmSettingRepository crmSettingRepository;

    private CrmConfigServiceImpl crmConfigService;
    private CrmConfigController crmConfigController;
    private AtomicReference<CrmSetting> storedSetting;

    @BeforeEach
    void setUp() {
        storedSetting = new AtomicReference<>();
        crmConfigService = new CrmConfigServiceImpl(crmSettingRepository);
        crmConfigController = new CrmConfigController(crmConfigService);

        lenient().when(crmSettingRepository.findBySettingKeyAndIsDeletedFalse(ICrmConfigService.KEY_LEAD_AUTO_SWITCHING_DAYS))
                .thenAnswer(inv -> Optional.ofNullable(storedSetting.get()));
        lenient().when(crmSettingRepository.saveAndFlush(any(CrmSetting.class)))
                .thenAnswer(inv -> {
                    CrmSetting s = inv.getArgument(0);
                    storedSetting.set(s);
                    return s;
                });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Falls back cleanly to default 15 days when setting is missing or invalid")
    void testDefaultAndFallbackBehavior() {
        assertEquals(15, crmConfigService.getLeadAutoSwitchingDays());
        CrmConfigResponse missingResp = crmConfigService.getConfig();
        assertEquals(15, missingResp.getLeadAutoSwitchingDays());
        assertEquals(15, missingResp.getDefaultLeadAutoSwitchingDays());

        storedSetting.set(CrmSetting.builder()
                .settingKey(ICrmConfigService.KEY_LEAD_AUTO_SWITCHING_DAYS)
                .settingValue("invalid-number")
                .build());
        assertEquals(15, crmConfigService.getLeadAutoSwitchingDays());
    }

    @Test
    @DisplayName("Updates persisted switching days dynamically and immediately reflects new value")
    void testUpdateAndImmediateReflection() throws Exception {
        SecurityContext ctx = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);
        when(auth.isAuthenticated()).thenReturn(true);
        when(auth.getName()).thenReturn("superadmin");
        when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);

        ResponseEntity<ApiResponse<CrmConfigResponse>> updated = crmConfigController.updateConfig(
                UpdateCrmConfigRequest.builder().leadAutoSwitchingDays(25).build());

        assertEquals(HttpStatus.OK, updated.getStatusCode());
        assertNotNull(updated.getBody());
        assertEquals(25, updated.getBody().getData().getLeadAutoSwitchingDays());
        assertEquals("superadmin", updated.getBody().getData().getUpdatedBy());
        assertEquals(25, crmConfigService.getLeadAutoSwitchingDays());

        ResponseEntity<ApiResponse<CrmConfigResponse>> fetched = crmConfigController.getConfig();
        assertEquals(25, fetched.getBody().getData().getLeadAutoSwitchingDays());
    }

    @Test
    @DisplayName("Rejects invalid negative, zero, null, or excessive values and enforces PreAuthorize RBAC")
    void testValidationAndRbacAnnotations() throws Exception {
        assertThrows(BadRequestException.class, () -> crmConfigService.updateConfig(null));
        assertThrows(BadRequestException.class,
                () -> crmConfigService.updateConfig(UpdateCrmConfigRequest.builder().leadAutoSwitchingDays(null).build()));
        assertThrows(BadRequestException.class,
                () -> crmConfigService.updateConfig(UpdateCrmConfigRequest.builder().leadAutoSwitchingDays(0).build()));
        assertThrows(BadRequestException.class,
                () -> crmConfigService.updateConfig(UpdateCrmConfigRequest.builder().leadAutoSwitchingDays(-3).build()));
        assertThrows(BadRequestException.class,
                () -> crmConfigService.updateConfig(UpdateCrmConfigRequest.builder().leadAutoSwitchingDays(4000).build()));

        PreAuthorize getAuth = CrmConfigController.class.getMethod("getConfig").getAnnotation(PreAuthorize.class);
        PreAuthorize putAuth = CrmConfigController.class.getMethod("updateConfig", UpdateCrmConfigRequest.class)
                .getAnnotation(PreAuthorize.class);
        assertNotNull(getAuth);
        assertNotNull(putAuth);
        assertTrue(getAuth.value().contains("SETTINGS_PROJECT_CONFIGURATION"));
        assertTrue(putAuth.value().contains("SETTINGS_PROJECT_CONFIGURATION"));
    }
}
