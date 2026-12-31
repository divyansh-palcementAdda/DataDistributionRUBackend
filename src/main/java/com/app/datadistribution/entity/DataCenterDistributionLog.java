package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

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
    name = "data_center_distribution_logs",
    indexes = {
        @Index(name = "idx_dc_dist_log_stage_time", columnList = "stage, attempt_timestamp"),
        @Index(name = "idx_dc_dist_log_record", columnList = "record_id, attempt_timestamp")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterDistributionLog extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "record_id", nullable = false)
    private DataCenterRecord record;

    @Column(name = "record_code", length = 60)
    private String recordCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 30)
    private DataCenterStage stage;

    @Column(name = "config_id")
    private UUID configId;

    @Column(name = "config_version")
    private Long configVersion;

    @Column(name = "trigger_event", length = 60)
    private String triggerEvent;

    @Column(name = "attempt_timestamp", nullable = false)
    @Builder.Default
    private LocalDateTime attemptTimestamp = LocalDateTime.now();

    @Column(name = "cursor_before")
    private Integer cursorBefore;

    @Column(name = "cursor_after")
    private Integer cursorAfter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_user_id")
    private User selectedUser;

    @Column(name = "selected_username", length = 100)
    private String selectedUsername;

    @Column(name = "result", nullable = false, length = 30)
    private String result;

    @Column(name = "user_workload_at_attempt")
    private Integer userWorkloadAtAttempt;

    @Column(name = "max_configured_workload")
    private Integer maxConfiguredWorkload;

    @Column(name = "skipped_users_json", columnDefinition = "TEXT")
    private String skippedUsersJson;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;
}
