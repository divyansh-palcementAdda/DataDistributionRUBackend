package com.app.datadistribution.dto.allocation;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConsideredUserDecisionDTO {
    private UUID userId;
    private String username;
    private String fullName;
    private int todayFollowUpsCount;
    private int followUpLimit;
    private int currentRawLeadsCount;
    private int rawLimit;
    private String outcome;
    private String skipReason;
    private String details;
}
