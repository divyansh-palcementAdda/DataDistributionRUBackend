package com.app.datadistribution.service.interfaces;

import java.util.UUID;

import com.app.datadistribution.dto.lead.BulkLeadResetToRawRequest;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResetToRawRequest;
import com.app.datadistribution.dto.lead.LeadResetToRawResponse;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;

public interface ILeadResetService {

    LeadResetToRawResponse resetLeadToRaw(UUID leadId, LeadResetToRawRequest request)
            throws BadRequestException, UnauthorizedException;

    BulkLeadResetToRawResponse bulkResetLeadsToRaw(BulkLeadResetToRawRequest request)
            throws BadRequestException, UnauthorizedException;
}
