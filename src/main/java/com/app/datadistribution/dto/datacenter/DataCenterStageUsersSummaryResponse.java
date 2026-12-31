package com.app.datadistribution.dto.datacenter;

import java.util.List;

import com.app.datadistribution.enums.DataCenterStage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageUsersSummaryResponse {

    private DataCenterStage stage;
    private List<DataCenterStageParticipantDTO> assignedUsers;
    private List<String> stagePermissionBundle;
    private List<String> permissionSyncEvents;
}
