package com.app.datadistribution.service.interfaces;

import java.util.UUID;

import com.app.datadistribution.dto.lead.LeadActionEnforcementDTO;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;

public interface ILeadActionEnforcementService {

    LeadActionEnforcementDTO checkActionEnforcement(UUID leadId, UUID userId)
            throws UnauthorizedException, BadRequestException;

    LeadActionEnforcementDTO checkActionEnforcement(UUID leadId)
            throws UnauthorizedException, BadRequestException;

    LeadActionEnforcementDTO checkActionEnforcement(Lead lead, User currentUser);

    boolean isLeadActionRequired(UUID leadId, UUID userId);

    boolean isQualifyingStatus(LeadStatus status);

    boolean isNotConnectedStatus(LeadStatus status);

    boolean isRegisteredStatus(LeadStatus status);

    boolean isBadStatus(LeadStatus status);

    boolean isNotInterestedStatus(LeadStatus status);

    default boolean isRawStatus(LeadStatus status) {
        if (status == null) return false;
        String code = status.getCode() != null ? status.getCode().trim().toUpperCase(java.util.Locale.ROOT) : "";
        String name = status.getName() != null ? status.getName().trim().toUpperCase(java.util.Locale.ROOT) : "";
        return "RAW".equals(code) || "RAW".equals(name);
    }

    default boolean isDuplicateAutoAllocationEligibleStatus(LeadStatus status) {
        if (status == null) return false;
        return isRawStatus(status) || isBadStatus(status) || isNotInterestedStatus(status) || isNotConnectedStatus(status);
    }
}
