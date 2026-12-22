package com.app.datadistribution.service.interfaces;

import com.app.datadistribution.dto.settings.CrmConfigResponse;
import com.app.datadistribution.dto.settings.UpdateCrmConfigRequest;
import com.app.datadistribution.exception.BadRequestException;

public interface ICrmConfigService {

    int DEFAULT_LEAD_AUTO_SWITCHING_DAYS = 15;
    String KEY_LEAD_AUTO_SWITCHING_DAYS = "LEAD_AUTO_SWITCHING_DAYS";

    CrmConfigResponse getConfig();

    int getLeadAutoSwitchingDays();

    CrmConfigResponse updateConfig(UpdateCrmConfigRequest request) throws BadRequestException;
}
