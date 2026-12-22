package com.app.datadistribution.dto.allocation;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationEngineConfigResponse {
    private boolean rulesEngineEnabled;
    private int maxDailyFollowUps;
    private int maxCurrentRawLeads;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
