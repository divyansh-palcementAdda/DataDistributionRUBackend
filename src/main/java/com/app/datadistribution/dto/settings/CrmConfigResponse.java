package com.app.datadistribution.dto.settings;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrmConfigResponse {
    private Integer leadAutoSwitchingDays;
    private Integer defaultLeadAutoSwitchingDays;
    private String registrationFormUrl;
    private LocalDateTime updatedAt;
    private String updatedBy;
}
