package com.app.datadistribution.entity;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterStage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "data_center_stage_field_configs",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_dcsfc_stage_field", columnNames = {"stage", "field_key"})
    },
    indexes = {
        @Index(name = "idx_dcsfc_stage", columnList = "stage")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageFieldConfig extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 30)
    private DataCenterStage stage;

    @Column(name = "field_key", nullable = false, length = 80)
    private String fieldKey;

    @Column(name = "field_label", nullable = false, length = 120)
    private String fieldLabel;

    @Column(name = "field_group", length = 100)
    private String fieldGroup;

    @Column(name = "mandatory_for_completion", nullable = false)
    @Builder.Default
    private boolean mandatoryForCompletion = false;

    @Column(name = "visible_by_default", nullable = false)
    @Builder.Default
    private boolean visibleByDefault = true;

    @Column(name = "editable_by_default", nullable = false)
    @Builder.Default
    private boolean editableByDefault = true;

    @Column(name = "display_order", nullable = false)
    @Builder.Default
    private int displayOrder = 0;
}
