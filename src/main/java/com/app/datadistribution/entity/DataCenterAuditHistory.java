package com.app.datadistribution.entity;

import java.time.LocalDateTime;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterAuditActionType;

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
    name = "data_center_audit_history",
    indexes = {
        @Index(name = "idx_dcah_record_id", columnList = "record_id"),
        @Index(name = "idx_dcah_action_type", columnList = "action_type"),
        @Index(name = "idx_dcah_action_at", columnList = "action_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterAuditHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private DataCenterRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 60)
    private DataCenterAuditActionType actionType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private User actorUser;

    @Column(name = "actor_username", length = 120)
    private String actorUsername;

    @Column(name = "field_changes_json", columnDefinition = "TEXT")
    private String fieldChangesJson;

    @Column(name = "details", columnDefinition = "TEXT")
    private String details;

    @Column(name = "action_at", nullable = false)
    private LocalDateTime actionAt;
}
