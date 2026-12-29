package com.app.datadistribution.dto.datacenter;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterBulkUserPermissionOverrideRequest {

    @NotEmpty(message = "At least one userId is required")
    private List<UUID> userIds;

    /**
     * Optional shortcut action: GRANT_ALL, REVOKE_ALL, INHERIT_ALL.
     * When omitted, `overrides` items are applied to every selected user.
     */
    private String bulkAction;

    private List<DataCenterUserPermissionOverrideRequest.PermissionOverrideItem> overrides;
}
