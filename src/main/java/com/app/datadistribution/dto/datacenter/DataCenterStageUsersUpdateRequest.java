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
public class DataCenterStageUsersUpdateRequest {

    @NotNull(message = "User IDs list is required")
    private List<UUID> userIds;
}
