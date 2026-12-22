package com.app.datadistribution.dto.allocation;

import java.util.ArrayList;
import java.util.List;

import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.LeadAllocationAttemptLog;
import com.app.datadistribution.entity.LeadAllocationRule;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationEvaluationResult {
    private boolean allocated;
    private AllocationAttemptStatus status;
    private LeadAllocationRule matchedRule;
    private User assignedUser;
    private Department assignedDepartment;
    private AllocationFailureReason failureReason;
    private String failureDetails;
    @Builder.Default
    private List<ConsideredUserDecisionDTO> consideredUsers = new ArrayList<>();
    private LeadAllocationAttemptLog attemptLog;
}
