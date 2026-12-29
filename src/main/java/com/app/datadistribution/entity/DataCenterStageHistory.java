package com.app.datadistribution.entity;

import java.time.LocalDateTime;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "data_center_stage_history",
    indexes = {
        @Index(name = "idx_dcsh_record_id", columnList = "record_id"),
        @Index(name = "idx_dcsh_changed_at", columnList = "changed_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterStageHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private DataCenterRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_stage", length = 30)
    private DataCenterStage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_stage", nullable = false, length = 30)
    private DataCenterStage toStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_validation_status", length = 30)
    private DataCenterValidationStatus fromValidationStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_validation_status", length = 30)
    private DataCenterValidationStatus toValidationStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_community_status", length = 30)
    private DataCenterCommunityStatus fromCommunityStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_community_status", length = 30)
    private DataCenterCommunityStatus toCommunityStatus;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by_user_id")
    private User changedByUser;

    @Column(name = "changed_by_username", length = 120)
    private String changedByUsername;

    @Column(name = "changed_at", nullable = false)
    private LocalDateTime changedAt;
}
