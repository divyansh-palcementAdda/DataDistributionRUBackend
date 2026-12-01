package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "lead_reset_audit_logs",
    indexes = {
        @Index(name = "idx_lral_lead_id", columnList = "lead_id"),
        @Index(name = "idx_lral_admin_id", columnList = "acting_admin_id"),
        @Index(name = "idx_lral_batch_id", columnList = "batch_id"),
        @Index(name = "idx_lral_created_at", columnList = "created_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeadResetAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "lead_id", nullable = false)
    private UUID leadId;

    @Column(name = "lead_code", length = 50)
    private String leadCode;

    @Column(name = "previous_status_id")
    private UUID previousStatusId;

    @Column(name = "previous_status_code", length = 100)
    private String previousStatusCode;

    @Column(name = "previous_status_name", length = 150)
    private String previousStatusName;

    @Column(name = "new_status_id", nullable = false)
    private UUID newStatusId;

    @Column(name = "new_status_code", nullable = false, length = 100)
    private String newStatusCode;

    @Column(name = "new_status_name", nullable = false, length = 150)
    private String newStatusName;

    @Column(name = "acting_admin_id", nullable = false)
    private UUID actingAdminId;

    @Column(name = "acting_admin_username", length = 150)
    private String actingAdminUsername;

    @Column(name = "operation_type", nullable = false, length = 50)
    @Builder.Default
    private String operationType = "RESET_TO_RAW";

    @Column(name = "history_handling", nullable = false, length = 50)
    private String historyHandling;

    @Column(name = "cleared_history_count", nullable = false)
    @Builder.Default
    private int clearedHistoryCount = 0;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "batch_id")
    private UUID batchId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
        if (this.operationType == null) {
            this.operationType = "RESET_TO_RAW";
        }
    }
}
