package com.app.datadistribution.dto.datacenter;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Aggregated stage statistics strictly scoped by caller's stage statistics permissions.
 * Unauthorized stage counts are left null so no later-stage operational details leak.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterDashboardStatsResponse {

    private Long totalCollected;
    private Long pendingValidation;
    private Long validated;
    private Long wrongNumber;
    private Long badData;
    private Long pendingCommunity;
    private Long communityCompleted;
    private Long readyForLeadTransfer;
    private Long transferredToLeads;
}
