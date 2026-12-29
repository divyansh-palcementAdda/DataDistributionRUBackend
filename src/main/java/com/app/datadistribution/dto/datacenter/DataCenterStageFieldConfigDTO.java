package com.app.datadistribution.dto.datacenter;

import java.util.UUID;

import com.app.datadistribution.enums.DataCenterStage;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageFieldConfigDTO {

    private UUID id;

    @NotNull
    private DataCenterStage stage;

    @NotBlank
    private String fieldKey;

    @NotBlank
    private String fieldLabel;

    private String fieldGroup;

    private boolean mandatoryForCompletion;

    private boolean visibleByDefault;

    private boolean editableByDefault;

    private int displayOrder;
}
