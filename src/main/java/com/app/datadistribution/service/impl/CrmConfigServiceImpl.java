package com.app.datadistribution.service.impl;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.dto.settings.CrmConfigResponse;
import com.app.datadistribution.dto.settings.UpdateCrmConfigRequest;
import com.app.datadistribution.entity.CrmSetting;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.repository.CrmSettingRepository;
import com.app.datadistribution.service.interfaces.ICrmConfigService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CrmConfigServiceImpl implements ICrmConfigService {

    private static final int MIN_SWITCHING_DAYS = 1;
    private static final int MAX_SWITCHING_DAYS = 3650;
    private static final String SWITCHING_DAYS_DESCRIPTION =
            "Number of days after which a duplicate lead in follow-up status becomes eligible for automatic switching.";

    private final CrmSettingRepository crmSettingRepository;

    @Override
    @Transactional(readOnly = true)
    public CrmConfigResponse getConfig() {
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_LEAD_AUTO_SWITCHING_DAYS)
                .orElse(null);

        int days = parseSwitchingDays(setting);
        return CrmConfigResponse.builder()
                .leadAutoSwitchingDays(days)
                .defaultLeadAutoSwitchingDays(DEFAULT_LEAD_AUTO_SWITCHING_DAYS)
                .updatedAt(setting != null ? setting.getUpdatedAt() : null)
                .updatedBy(setting != null ? setting.getUpdatedBy() : null)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public int getLeadAutoSwitchingDays() {
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_LEAD_AUTO_SWITCHING_DAYS)
                .orElse(null);
        return parseSwitchingDays(setting);
    }

    @Override
    @Transactional
    public CrmConfigResponse updateConfig(UpdateCrmConfigRequest request) throws BadRequestException {
        if (request == null || request.getLeadAutoSwitchingDays() == null) {
            throw new BadRequestException("Lead auto-switching days is required.");
        }
        int days = request.getLeadAutoSwitchingDays();
        if (days < MIN_SWITCHING_DAYS || days > MAX_SWITCHING_DAYS) {
            throw new BadRequestException("Lead auto-switching days must be between "
                    + MIN_SWITCHING_DAYS + " and " + MAX_SWITCHING_DAYS + ".");
        }

        String actor = resolveCurrentActor();
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_LEAD_AUTO_SWITCHING_DAYS)
                .orElseGet(() -> CrmSetting.builder()
                        .settingKey(KEY_LEAD_AUTO_SWITCHING_DAYS)
                        .description(SWITCHING_DAYS_DESCRIPTION)
                        .build());

        setting.setSettingValue(String.valueOf(days));
        if (setting.getDescription() == null || setting.getDescription().isBlank()) {
            setting.setDescription(SWITCHING_DAYS_DESCRIPTION);
        }
        setting.setUpdatedBy(actor);
        if (setting.getId() == null && setting.getCreatedBy() == null) {
            setting.setCreatedBy(actor);
        }

        CrmSetting saved = crmSettingRepository.saveAndFlush(setting);
        log.info("CRM setting {} updated to {} days by {}", KEY_LEAD_AUTO_SWITCHING_DAYS, days, actor);

        return CrmConfigResponse.builder()
                .leadAutoSwitchingDays(days)
                .defaultLeadAutoSwitchingDays(DEFAULT_LEAD_AUTO_SWITCHING_DAYS)
                .updatedAt(saved.getUpdatedAt())
                .updatedBy(saved.getUpdatedBy())
                .build();
    }

    private int parseSwitchingDays(CrmSetting setting) {
        if (setting == null || setting.getSettingValue() == null || setting.getSettingValue().isBlank()) {
            return DEFAULT_LEAD_AUTO_SWITCHING_DAYS;
        }
        try {
            int parsed = Integer.parseInt(setting.getSettingValue().trim());
            if (parsed < MIN_SWITCHING_DAYS || parsed > MAX_SWITCHING_DAYS) {
                log.warn("Invalid stored {} value '{}'; falling back to default {}",
                        KEY_LEAD_AUTO_SWITCHING_DAYS, setting.getSettingValue(), DEFAULT_LEAD_AUTO_SWITCHING_DAYS);
                return DEFAULT_LEAD_AUTO_SWITCHING_DAYS;
            }
            return parsed;
        } catch (NumberFormatException ex) {
            log.warn("Unparseable {} value '{}'; falling back to default {}",
                    KEY_LEAD_AUTO_SWITCHING_DAYS, setting.getSettingValue(), DEFAULT_LEAD_AUTO_SWITCHING_DAYS);
            return DEFAULT_LEAD_AUTO_SWITCHING_DAYS;
        }
    }

    private String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "SYSTEM";
    }
}
