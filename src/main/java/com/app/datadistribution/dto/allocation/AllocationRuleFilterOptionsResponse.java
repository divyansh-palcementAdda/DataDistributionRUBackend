package com.app.datadistribution.dto.allocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.dto.dropdown.CourseDropdownResponse;
import com.app.datadistribution.dto.dropdown.DropdownOptionResponse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Synchronized master filter options for Lead Allocation Rule creation and editing,
 * derived strictly from canonical database master relationships.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationRuleFilterOptionsResponse {

    @Builder.Default
    private List<DropdownOptionResponse> programs = new ArrayList<>();

    @Builder.Default
    private List<CourseDropdownResponse> courses = new ArrayList<>();

    @Builder.Default
    private List<DropdownOptionResponse> courseTypes = new ArrayList<>();

    @Builder.Default
    private List<DropdownOptionResponse> boards = new ArrayList<>();

    @Builder.Default
    private List<DropdownOptionResponse> streams = new ArrayList<>();

    @Builder.Default
    private List<DropdownOptionResponse> grades = new ArrayList<>();

    @Builder.Default
    private List<DropdownOptionResponse> leadSources = new ArrayList<>();

    @Builder.Default
    private List<UUID> invalidProgramIds = new ArrayList<>();

    @Builder.Default
    private List<UUID> invalidCourseIds = new ArrayList<>();

    @Builder.Default
    private List<UUID> invalidCourseTypeIds = new ArrayList<>();

    @Builder.Default
    private List<String> warnings = new ArrayList<>();
}
