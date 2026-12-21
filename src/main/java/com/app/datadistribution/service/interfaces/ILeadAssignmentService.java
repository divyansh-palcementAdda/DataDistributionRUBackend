package com.app.datadistribution.service.interfaces;

import java.util.List;
import java.util.UUID;

import com.app.datadistribution.dto.lead.DuplicateAllocationResult;
import com.app.datadistribution.dto.lead.LeadAssignmentHistoryResponse;
import com.app.datadistribution.dto.lead.LeadAssignmentRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;

public interface ILeadAssignmentService {
    LeadResponse assignLead(UUID leadId, LeadAssignmentRequest request) throws UnauthorizedException, BadRequestException;
    List<LeadAssignmentHistoryResponse> getAssignmentHistoryByLeadId(UUID leadId) throws UnauthorizedException;

    default DuplicateAllocationResult allocateDuplicateLeadToCreator(UUID leadId, User creator, String reason)
            throws BadRequestException, UnauthorizedException {
        return DuplicateAllocationResult.builder()
                .allocated(false)
                .reason("Duplicate auto-allocation not supported")
                .build();
    }
}
