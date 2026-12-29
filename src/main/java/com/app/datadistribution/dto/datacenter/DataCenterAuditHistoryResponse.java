package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterAuditActionType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterAuditHistoryResponse {

    private UUID id;
    private UUID recordId;
    private DataCenterAuditActionType actionType;
    private String actorUsername;
    private String fieldChangesJson;
    private String details;
    private LocalDateTime actionAt;
}
