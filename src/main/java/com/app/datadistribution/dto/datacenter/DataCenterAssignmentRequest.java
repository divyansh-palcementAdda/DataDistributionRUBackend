package com.app.datadistribution.dto.datacenter;

import java.util.UUID;

import com.app.datadistribution.enums.DataCenterStage;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterAssignmentRequest {

    @NotNull(message = "Target stage is required")
    private DataCenterStage stage;

    @NotNull(message = "Assigned user ID is required")
    private UUID assignedToUserId;

    private String remarks;
}
