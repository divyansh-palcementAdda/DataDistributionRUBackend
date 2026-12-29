package com.app.datadistribution.entity;

import java.time.LocalDateTime;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterStage;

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
    name = "data_center_record_assignments",
    indexes = {
        @Index(name = "idx_dcra_record_id", columnList = "record_id"),
        @Index(name = "idx_dcra_new_owner", columnList = "new_owner_user_id")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterRecordAssignment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private DataCenterRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 30)
    private DataCenterStage stage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_owner_user_id")
    private User previousOwnerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_owner_user_id")
    private User newOwnerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_by_user_id")
    private User assignedByUser;

    @Column(name = "remarks", length = 500)
    private String remarks;

    @Column(name = "assigned_at", nullable = false)
    private LocalDateTime assignedAt;
}
