package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterTransferHistoryResponse {

    private UUID id;
    private UUID recordId;
    private String recordCode;
    private UUID leadSourceId;
    private String leadSourceName;
    private String transferStatus;
    private UUID targetLeadId;
    private String targetLeadCode;
    private String outcomeDetails;
    private String errorMessage;
    private String initiatedByUsername;
    private LocalDateTime attemptedAt;
}
