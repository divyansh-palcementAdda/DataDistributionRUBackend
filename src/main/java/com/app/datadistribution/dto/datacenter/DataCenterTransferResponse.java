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
public class DataCenterTransferResponse {

    private UUID recordId;
    private String recordCode;
    private boolean transferred;
    private boolean duplicateLeadMatched;
    private String transferStatus;
    private UUID leadId;
    private String leadCode;
    private String leadSourceName;
    private LocalDateTime transferredAt;
    private String message;
}
