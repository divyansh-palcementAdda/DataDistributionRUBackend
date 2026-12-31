package com.app.datadistribution.dto.datacenter;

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
public class DataCenterStageParticipantDTO {

    private UUID id;
    private DataCenterStage stage;
    private UUID userId;
    private String username;
    private String fullName;
    private String email;
    private boolean userAccountActive;
    private boolean participantActive;
    private Integer sortOrder;
    private long activeWorkloadCount;
    private boolean hasStagePermission;
    private List<String> autoPermissionsApplied;
}
