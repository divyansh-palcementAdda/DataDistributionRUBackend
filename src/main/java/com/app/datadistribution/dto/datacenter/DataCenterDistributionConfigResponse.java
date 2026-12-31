package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterStage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterDistributionConfigResponse {

    private UUID id;
    private DataCenterStage stage;
    private boolean enabled;
    private Integer maxActiveAssignments;
    private Integer roundRobinCursor;
    private UUID lastAssignedUserId;
    private String lastAssignedUsername;
    private LocalDateTime lastAssignedAt;
    private Long configVersion;
    private List<DataCenterStageParticipantDTO> participants;
}
