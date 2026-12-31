package com.app.datadistribution.entity;

import java.time.LocalDateTime;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterStage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "data_center_stage_distribution_configs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageDistributionConfig extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, unique = true, length = 30)
    private DataCenterStage stage;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = false;

    @Column(name = "max_active_assignments", nullable = false)
    @Builder.Default
    private Integer maxActiveAssignments = 50;

    @Column(name = "round_robin_cursor", nullable = false)
    @Builder.Default
    private Integer roundRobinCursor = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_assigned_user_id")
    private User lastAssignedUser;

    @Column(name = "last_assigned_at")
    private LocalDateTime lastAssignedAt;

    @Column(name = "config_version", nullable = false)
    @Builder.Default
    private Long configVersion = 1L;
}
