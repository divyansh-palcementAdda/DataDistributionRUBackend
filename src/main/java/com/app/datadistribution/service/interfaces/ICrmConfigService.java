package com.app.datadistribution.service.interfaces;

import java.util.Optional;

import com.app.datadistribution.dto.settings.CrmConfigResponse;
import com.app.datadistribution.dto.settings.UpdateCrmConfigRequest;
import com.app.datadistribution.exception.BadRequestException;

public interface ICrmConfigService {

    int DEFAULT_LEAD_AUTO_SWITCHING_DAYS = 15;
    String KEY_LEAD_AUTO_SWITCHING_DAYS = "LEAD_AUTO_SWITCHING_DAYS";
    String KEY_WHATSAPP_REGISTRATION_FORM_URL = "WHATSAPP_REGISTRATION_FORM_URL";

    CrmConfigResponse getConfig();

    int getLeadAutoSwitchingDays();

    Optional<String> getRegistrationFormUrl();

    CrmConfigResponse updateConfig(UpdateCrmConfigRequest request) throws BadRequestException;
}
