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
    private UUID leadSourceId;
    private UUID gradeId;
    private UUID courseTypeId;
    private UUID streamId;

    public List<UUID> resolveEffectiveTargetUserIds() {
        Set<UUID> merged = new LinkedHashSet<>();
        if (targetUserIds != null) {
            for (UUID id : targetUserIds) {
                if (id != null) merged.add(id);
            }
        }
        if (targetUserId != null) {
            merged.add(targetUserId);
        }
        return new ArrayList<>(merged);
    }

    public List<UUID> resolveEffectiveTargetDepartmentIds() {
        Set<UUID> merged = new LinkedHashSet<>();
        if (targetDepartmentIds != null) {
            for (UUID id : targetDepartmentIds) {
                if (id != null) merged.add(id);
            }
        }
        if (targetDepartmentId != null) {
            merged.add(targetDepartmentId);
        }
        return new ArrayList<>(merged);
    }
}
