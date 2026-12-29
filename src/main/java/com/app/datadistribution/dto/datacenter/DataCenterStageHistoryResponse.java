package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageHistoryResponse {

    private UUID id;
    private UUID recordId;
    private DataCenterStage fromStage;
    private DataCenterStage toStage;
    private DataCenterValidationStatus fromValidationStatus;
    private DataCenterValidationStatus toValidationStatus;
    private DataCenterCommunityStatus fromCommunityStatus;
    private DataCenterCommunityStatus toCommunityStatus;
    private String reason;
    private String remarks;
    private String changedByUsername;
    private LocalDateTime changedAt;
}
