package com.app.datadistribution.dto.allocation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationAttemptLogResponse {
    private UUID id;
    private UUID leadId;
    private String leadCode;

    private UUID leadSourceId;
    private String leadSourceName;
    private UUID courseId;
    private String courseName;
    private UUID programId;
    private String programName;
    private UUID boardId;
    private String boardName;
    private UUID gradeId;
    private String gradeName;
    private UUID courseTypeId;
    private String courseTypeName;
    private UUID streamId;
    private String streamName;

    private UUID matchingRuleId;
    private String matchingRuleName;
    private Integer matchingRulePriority;

    private AllocationTargetType targetType;
    private UUID targetUserId;
    private String targetUserName;
    private UUID targetDepartmentId;
    private String targetDepartmentName;

    private LocalDateTime attemptTime;
    private AllocationAttemptStatus resultStatus;

    private UUID assignedUserId;
    private String assignedUserName;

    private AllocationFailureReason failureReason;
    private String failureDetails;
    @Builder.Default
    private List<ConsideredUserDecisionDTO> consideredUsers = new ArrayList<>();
    private Integer skippedUsersCount;

    private String initiatingSource;
    private String initiatingActor;
}
