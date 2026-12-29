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
public class DataCenterImportBatchResponse {

    private UUID id;
    private String batchCode;
    private String fileName;
    private String collectionSource;
    private String collectionCampaign;
    private String uploadedByUsername;
    private int totalRows;
    private int acceptedRows;
    private int duplicateRows;
    private int failedRows;
    private int updatedRows;
    private String status;
    private LocalDateTime createdAt;
}
