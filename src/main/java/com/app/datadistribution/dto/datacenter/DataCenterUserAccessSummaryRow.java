package com.app.datadistribution.dto.datacenter;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterUserAccessSummaryRow {

    private UUID userId;
    private String fullName;
    private String username;
    private String email;
    private String roleName;
    private boolean active;

    private int totalPermissions;
    private int effectiveGrantedCount;
    private int explicitGrantCount;
    private int explicitRevokeCount;

    /**
     * ALL_GRANTED, PARTIALLY_GRANTED, NO_GRANTS
     */
    private String grantStatus;
}
