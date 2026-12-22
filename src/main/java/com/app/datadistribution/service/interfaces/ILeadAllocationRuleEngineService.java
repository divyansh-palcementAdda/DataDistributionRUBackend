package com.app.datadistribution.service.interfaces;

import com.app.datadistribution.dto.allocation.AllocationEvaluationResult;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.User;

public interface ILeadAllocationRuleEngineService {

    AllocationEvaluationResult evaluateAndAllocate(Lead lead, User actor, String initiatingSource);
}
