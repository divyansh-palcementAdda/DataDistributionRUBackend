package com.app.datadistribution.dto.datacenter;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterAccessSummaryResponse {

    private UUID userId;
    private String username;
    private boolean adminAccess;
    private Set<String> effectivePermissions;
    private Map<String, Boolean> readableFields;
    private Map<String, Boolean> writableFields;
    private List<DataCenterStageFieldConfigDTO> stageFieldConfigs;
}
