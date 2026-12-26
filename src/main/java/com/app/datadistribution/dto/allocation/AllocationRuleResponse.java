package com.app.datadistribution.dto.allocation;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.AllocationTargetType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationRuleResponse {
    private UUID id;
    private String ruleName;
    private String description;
    private boolean enabled;
    private Integer priority;
    private int specificityCount;

    private AllocationTargetType targetType;
    private UUID targetUserId;
    private String targetUserName;
    private String targetUserUsername;
    @Builder.Default
    private List<UUID> targetUserIds = new ArrayList<>();
    @Builder.Default
    private List<TargetUserSummary> targetUsers = new ArrayList<>();

    private UUID targetDepartmentId;
    private String targetDepartmentName;
    @Builder.Default
    private List<UUID> targetDepartmentIds = new ArrayList<>();
    @Builder.Default
    private List<TargetDepartmentSummary> targetDepartments = new ArrayList<>();

    private UUID courseId;
    private String courseName;
    @Builder.Default
    private List<UUID> courseIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> courses = new ArrayList<>();

    private UUID programId;
    private String programName;
    @Builder.Default
    private List<UUID> programIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> programs = new ArrayList<>();

    private UUID leadSourceId;
    private String leadSourceName;
    @Builder.Default
    private List<UUID> leadSourceIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> leadSources = new ArrayList<>();

    private UUID gradeId;
    private String gradeName;
    @Builder.Default
    private List<UUID> gradeIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> grades = new ArrayList<>();

    private UUID courseTypeId;
    private String courseTypeName;
    @Builder.Default
    private List<UUID> courseTypeIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> courseTypes = new ArrayList<>();

    private UUID boardId;
    private String boardName;
    @Builder.Default
    private List<UUID> boardIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> boards = new ArrayList<>();

    private UUID streamId;
    private String streamName;
    @Builder.Default
    private List<UUID> streamIds = new ArrayList<>();
    @Builder.Default
    private List<ConditionOptionSummary> streams = new ArrayList<>();

    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetUserSummary {
        private UUID id;
        private String name;
        private String username;
        private String departmentNames;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TargetDepartmentSummary {
        private UUID id;
        private String name;
        private String code;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConditionOptionSummary {
        private UUID id;
        private String name;
        private String code;
    }
}
