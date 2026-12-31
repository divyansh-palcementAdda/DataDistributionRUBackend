package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterStage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterDistributionLogResponse {

    private UUID id;
    private UUID recordId;
    private String recordCode;
    private DataCenterStage stage;
    private UUID configId;
    private Long configVersion;
    private String triggerEvent;
    private LocalDateTime attemptTimestamp;
    private Integer cursorBefore;
    private Integer cursorAfter;
    private UUID selectedUserId;
    private String selectedUsername;
    private String result;
    private Integer userWorkloadAtAttempt;
    private Integer maxConfiguredWorkload;
    private String skippedUsersJson;
    private String failureReason;
}
