package com.app.datadistribution.dto.lead;

import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BulkLeadResetToRawResponse {
    private UUID batchId;
    private int totalRequested;
    private int successfulCount;
    private int failedCount;
    private int skippedCount;
    private String historyHandling;
    private List<BulkLeadResetItemResult> results;
}
