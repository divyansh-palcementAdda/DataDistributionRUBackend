package com.app.datadistribution.dto.allocation;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateAllocationEngineConfigRequest {

    @NotNull(message = "rulesEngineEnabled flag is required.")
    private Boolean rulesEngineEnabled;
}
