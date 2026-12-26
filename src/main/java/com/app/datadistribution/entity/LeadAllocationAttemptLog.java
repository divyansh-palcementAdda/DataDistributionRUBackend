package com.app.datadistribution.entity;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "lead_allocation_attempt_logs",
    indexes = {
        @Index(name = "idx_laal_lead_id", columnList = "lead_id"),
        @Index(name = "idx_laal_attempt_time", columnList = "attempt_time"),
        @Index(name = "idx_laal_result_status", columnList = "result_status"),
        @Index(name = "idx_laal_failure_reason", columnList = "failure_reason"),
        @Index(name = "idx_laal_matching_rule", columnList = "matching_rule_id"),
        @Index(name = "idx_laal_target_dept", columnList = "target_department_id"),
        @Index(name = "idx_laal_assigned_user", columnList = "assigned_user_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeadAllocationAttemptLog extends BaseEntity {

    @Column(name = "lead_id")
    private UUID leadId;

    @Column(name = "lead_code", length = 60)
    private String leadCode;

    @Column(name = "lead_source_id")
    private UUID leadSourceId;

    @Column(name = "lead_source_name", length = 150)
    private String leadSourceName;

    @Column(name = "course_id")
    private UUID courseId;

    @Column(name = "course_name", length = 200)
    private String courseName;

    @Column(name = "program_id")
    private UUID programId;

    @Column(name = "program_name", length = 200)
    private String programName;

    @Column(name = "board_id")
    private UUID boardId;

    @Column(name = "board_name", length = 150)
    private String boardName;

    @Column(name = "grade_id")
    private UUID gradeId;

    @Column(name = "grade_name", length = 100)
    private String gradeName;

    @Column(name = "course_type_id")
    private UUID courseTypeId;

    @Column(name = "course_type_name", length = 100)
    private String courseTypeName;

    @Column(name = "stream_id")
    private UUID streamId;

    @Column(name = "stream_name", length = 100)
    private String streamName;

    @Column(name = "matching_rule_id")
    private UUID matchingRuleId;

    @Column(name = "matching_rule_name", length = 150)
    private String matchingRuleName;

    @Column(name = "matching_rule_priority")
    private Integer matchingRulePriority;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 30)
    private AllocationTargetType targetType;

    @Column(name = "target_user_id")
    private UUID targetUserId;

    @Column(name = "target_user_name", length = 500)
    private String targetUserName;

    @Column(name = "target_department_id")
    private UUID targetDepartmentId;

    @Column(name = "target_department_name", length = 500)
    private String targetDepartmentName;

    @Column(name = "attempt_time", nullable = false)
    private LocalDateTime attemptTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_status", nullable = false, length = 40)
    private AllocationAttemptStatus resultStatus;

    @Column(name = "assigned_user_id")
    private UUID assignedUserId;

    @Column(name = "assigned_user_name", length = 150)
    private String assignedUserName;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_reason", length = 100)
    private AllocationFailureReason failureReason;

    @Column(name = "failure_details", columnDefinition = "TEXT")
    private String failureDetails;

    @Column(name = "considered_users_json", columnDefinition = "TEXT")
    private String consideredUsersJson;

    @Column(name = "skipped_users_count")
    private Integer skippedUsersCount;

    @Column(name = "initiating_source", length = 60)
    private String initiatingSource;

    @Column(name = "initiating_actor", length = 150)
    private String initiatingActor;
}
