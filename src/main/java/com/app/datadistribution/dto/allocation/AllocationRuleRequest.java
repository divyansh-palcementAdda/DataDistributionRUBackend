package com.app.datadistribution.dto.allocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.app.datadistribution.enums.AllocationTargetType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationRuleRequest {

    @NotBlank(message = "Rule name is required.")
    @Size(max = 150, message = "Rule name must not exceed 150 characters.")
    private String ruleName;

    @Size(max = 500, message = "Description must not exceed 500 characters.")
    private String description;

    @NotNull(message = "Enabled status is required.")
    @Builder.Default
    private Boolean enabled = Boolean.TRUE;

    @NotNull(message = "Priority is required.")
    @Min(value = 1, message = "Priority must be at least 1 (1 is highest).")
    @Max(value = 10000, message = "Priority must not exceed 10000.")
    private Integer priority;

    @NotNull(message = "Target type is required.")
    private AllocationTargetType targetType;

    private UUID targetUserId;
    private List<UUID> targetUserIds;
    private UUID targetDepartmentId;
    private List<UUID> targetDepartmentIds;

    private UUID courseId;
    private List<UUID> courseIds;
    private List<UUID> programIds;
    private UUID leadSourceId;
    private List<UUID> leadSourceIds;
    private UUID gradeId;
    private List<UUID> gradeIds;
    private UUID courseTypeId;
    private List<UUID> courseTypeIds;
    private List<UUID> boardIds;
    private UUID streamId;
    private List<UUID> streamIds;

    public List<UUID> resolveEffectiveTargetUserIds() {
        return mergeIds(targetUserIds, targetUserId);
    }

    public List<UUID> resolveEffectiveTargetDepartmentIds() {
        return mergeIds(targetDepartmentIds, targetDepartmentId);
    }

    public List<UUID> resolveEffectiveProgramIds() {
        return mergeIds(programIds, null);
    }

    public List<UUID> resolveEffectiveCourseIds() {
        return mergeIds(courseIds, courseId);
    }

    public List<UUID> resolveEffectiveCourseTypeIds() {
        return mergeIds(courseTypeIds, courseTypeId);
    }

    public List<UUID> resolveEffectiveBoardIds() {
        return mergeIds(boardIds, null);
    }

    public List<UUID> resolveEffectiveStreamIds() {
        return mergeIds(streamIds, streamId);
    }

    public List<UUID> resolveEffectiveGradeIds() {
        return mergeIds(gradeIds, gradeId);
    }

    public List<UUID> resolveEffectiveLeadSourceIds() {
        return mergeIds(leadSourceIds, leadSourceId);
    }

    private static List<UUID> mergeIds(List<UUID> ids, UUID singleId) {
        Set<UUID> merged = new LinkedHashSet<>();
        if (ids != null) {
            for (UUID id : ids) {
                if (id != null) merged.add(id);
            }
        }
        if (singleId != null) {
            merged.add(singleId);
        }
        return new ArrayList<>(merged);
    }
}
