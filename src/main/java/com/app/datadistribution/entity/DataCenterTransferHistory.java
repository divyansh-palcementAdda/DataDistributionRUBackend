package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.common.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
    name = "data_center_transfer_history",
    indexes = {
        @Index(name = "idx_dcth_record_id", columnList = "record_id"),
        @Index(name = "idx_dcth_status", columnList = "transfer_status"),
        @Index(name = "idx_dcth_attempted_at", columnList = "attempted_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterTransferHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private DataCenterRecord record;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_source_id")
    private LeadSource leadSource;

    @Column(name = "lead_source_name", length = 150)
    private String leadSourceName;

    @Column(name = "transfer_status", nullable = false, length = 40)
    private String transferStatus;

    @Column(name = "target_lead_id")
    private UUID targetLeadId;

    @Column(name = "target_lead_code", length = 60)
    private String targetLeadCode;

    @Column(name = "outcome_details", columnDefinition = "TEXT")
    private String outcomeDetails;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "initiated_by_user_id")
    private User initiatedByUser;

    @Column(name = "initiated_by_username", length = 120)
    private String initiatedByUsername;

    @Column(name = "attempted_at", nullable = false)
    private LocalDateTime attemptedAt;
}
