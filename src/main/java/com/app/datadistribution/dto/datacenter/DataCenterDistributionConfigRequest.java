package com.app.datadistribution.dto.datacenter;

import java.util.List;
import java.util.UUID;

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
public class DataCenterDistributionConfigRequest {

    @NotNull(message = "Enabled flag is required")
    private Boolean enabled;

    @NotNull(message = "Max active assignments limit is required")
    @Min(value = 1, message = "Max active assignments must be at least 1")
    private Integer maxActiveAssignments;

    private List<ParticipantItem> participants;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ParticipantItem {
        @NotNull(message = "User ID is required")
        private UUID userId;
        private Integer sortOrder;
        private Boolean active;
    }
}
