package com.app.datadistribution.service.interfaces;

import java.time.LocalDate;
import java.util.UUID;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.allocation.AllocationAttemptLogResponse;
import com.app.datadistribution.dto.allocation.AllocationEngineConfigResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleRequest;
import com.app.datadistribution.dto.allocation.AllocationRuleResponse;
import com.app.datadistribution.dto.allocation.UpdateAllocationEngineConfigRequest;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.exception.BadRequestException;

public interface ILeadAllocationRuleService {

    PageResponseDTO<AllocationRuleResponse> getRules(
            int page,
            int size,
            String sortBy,
            String sortDir,
            String search,
            Boolean enabled,
            AllocationTargetType targetType,
            UUID courseId,
            UUID leadSourceId,
            UUID gradeId,
            UUID courseTypeId,
            UUID streamId);

    AllocationRuleResponse getRuleById(UUID id);

    AllocationRuleResponse createRule(AllocationRuleRequest request) throws BadRequestException;

    AllocationRuleResponse updateRule(UUID id, AllocationRuleRequest request) throws BadRequestException;

    AllocationRuleResponse toggleRuleStatus(UUID id, boolean enabled);

    void deleteRule(UUID id);

    PageResponseDTO<AllocationAttemptLogResponse> getAttemptLogs(
            int page,
            int size,
            String sortBy,
            String sortDir,
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason);

    String exportAttemptLogsCsv(
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason);

    AllocationEngineConfigResponse getConfiguration();

    AllocationEngineConfigResponse updateConfiguration(UpdateAllocationEngineConfigRequest request) throws BadRequestException;
}
