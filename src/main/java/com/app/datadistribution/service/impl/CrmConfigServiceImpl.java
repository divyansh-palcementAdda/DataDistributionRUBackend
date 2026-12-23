package com.app.datadistribution.service.impl;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.Optional;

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
    private static final int MAX_URL_LENGTH = 500;
    private static final String SWITCHING_DAYS_DESCRIPTION =
            "Number of days after which a duplicate lead in follow-up status becomes eligible for automatic switching.";
    private static final String REGISTRATION_URL_DESCRIPTION =
            "Dynamic student registration form URL injected into {{registrationFormLink}} for WhatsApp messaging.";

    private final CrmSettingRepository crmSettingRepository;

    @Override
    @Transactional(readOnly = true)
    public CrmConfigResponse getConfig() {
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_LEAD_AUTO_SWITCHING_DAYS)
                .orElse(null);
        CrmSetting urlSetting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_WHATSAPP_REGISTRATION_FORM_URL)
                .orElse(null);

        int days = parseSwitchingDays(setting);
        String regUrl = normalizeStoredUrl(urlSetting);
        LocalDateTime latestUpdatedAt = latestTimestamp(
                setting != null ? setting.getUpdatedAt() : null,
                urlSetting != null ? urlSetting.getUpdatedAt() : null);
        String latestUpdatedBy = (urlSetting != null && urlSetting.getUpdatedAt() != null
                && (setting == null || setting.getUpdatedAt() == null || urlSetting.getUpdatedAt().isAfter(setting.getUpdatedAt())))
                ? urlSetting.getUpdatedBy()
                : (setting != null ? setting.getUpdatedBy() : null);

        return CrmConfigResponse.builder()
                .leadAutoSwitchingDays(days)
                .defaultLeadAutoSwitchingDays(DEFAULT_LEAD_AUTO_SWITCHING_DAYS)
                .registrationFormUrl(regUrl)
                .updatedAt(latestUpdatedAt)
                .updatedBy(latestUpdatedBy)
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
    @Transactional(readOnly = true)
    public Optional<String> getRegistrationFormUrl() {
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_WHATSAPP_REGISTRATION_FORM_URL)
                .orElse(null);
        String url = normalizeStoredUrl(setting);
        return (url == null || url.isBlank()) ? Optional.empty() : Optional.of(url);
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

        String normalizedUrl = null;
        if (request.getRegistrationFormUrl() != null) {
            normalizedUrl = validateAndNormalizeUrl(request.getRegistrationFormUrl());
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

        String savedUrl;
        if (normalizedUrl != null) {
            CrmSetting urlSetting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(KEY_WHATSAPP_REGISTRATION_FORM_URL)
                    .orElseGet(() -> CrmSetting.builder()
                            .settingKey(KEY_WHATSAPP_REGISTRATION_FORM_URL)
                            .description(REGISTRATION_URL_DESCRIPTION)
                            .build());
            urlSetting.setSettingValue(normalizedUrl);
            if (urlSetting.getDescription() == null || urlSetting.getDescription().isBlank()) {
                urlSetting.setDescription(REGISTRATION_URL_DESCRIPTION);
            }
            urlSetting.setUpdatedBy(actor);
            if (urlSetting.getId() == null && urlSetting.getCreatedBy() == null) {
                urlSetting.setCreatedBy(actor);
            }
            crmSettingRepository.saveAndFlush(urlSetting);
            savedUrl = normalizedUrl;
            log.info("CRM setting {} updated by {}", KEY_WHATSAPP_REGISTRATION_FORM_URL, actor);
        } else {
            savedUrl = getRegistrationFormUrl().orElse("");
        }

        log.info("CRM setting {} updated to {} days by {}", KEY_LEAD_AUTO_SWITCHING_DAYS, days, actor);

        return CrmConfigResponse.builder()
                .leadAutoSwitchingDays(days)
                .defaultLeadAutoSwitchingDays(DEFAULT_LEAD_AUTO_SWITCHING_DAYS)
                .registrationFormUrl(savedUrl)
                .updatedAt(saved.getUpdatedAt())
                .updatedBy(saved.getUpdatedBy())
                .build();
    }

    private String validateAndNormalizeUrl(String rawUrl) throws BadRequestException {
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new BadRequestException("Registration form URL must not exceed " + MAX_URL_LENGTH + " characters.");
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) || uri.getHost() == null) {
                throw new BadRequestException("Registration form URL must be a valid http:// or https:// URL.");
            }
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Registration form URL is not a valid URL.");
        }
        return trimmed;
    }

    private String normalizeStoredUrl(CrmSetting urlSetting) {
        if (urlSetting == null || urlSetting.getSettingValue() == null) {
            return "";
        }
        return urlSetting.getSettingValue().trim();
    }

    private LocalDateTime latestTimestamp(LocalDateTime a, LocalDateTime b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.isAfter(b) ? a : b;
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
