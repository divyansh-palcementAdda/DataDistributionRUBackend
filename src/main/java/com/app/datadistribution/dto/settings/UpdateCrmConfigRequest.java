package com.app.datadistribution.dto.settings;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCrmConfigRequest {

    @NotNull(message = "Lead auto-switching days is required.")
    @Min(value = 1, message = "Lead auto-switching days must be at least 1.")
    @Max(value = 3650, message = "Lead auto-switching days must not exceed 3650.")
    private Integer leadAutoSwitchingDays;

    private String registrationFormUrl;
}
