package com.app.datadistribution.dto.datacenter;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterUserPermissionOverrideRequest {

    @NotNull(message = "User ID is required")
    private UUID userId;

    private List<PermissionOverrideItem> overrides;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionOverrideItem {
        private String permissionName;
        /**
         * GRANT, REVOKE, or INHERIT (removes override so role permission governs).
         */
        private String grantType;
    }
}
