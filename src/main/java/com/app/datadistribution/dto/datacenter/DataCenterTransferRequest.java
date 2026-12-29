package com.app.datadistribution.dto.datacenter;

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
public class DataCenterTransferRequest {

    @NotNull(message = "Lead source ID is required at transfer time")
    private UUID leadSourceId;

    private String sourceDetails;

    private String remarks;
}
