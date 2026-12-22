package com.app.datadistribution.entity;

import java.util.LinkedHashSet;
import java.util.Set;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.AllocationTargetType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "lead_allocation_rules",
    indexes = {
        @Index(name = "idx_lar_enabled_priority", columnList = "enabled, priority, is_deleted"),
        @Index(name = "idx_lar_course", columnList = "course_id"),
        @Index(name = "idx_lar_source", columnList = "lead_source_id"),
        @Index(name = "idx_lar_grade", columnList = "grade_id"),
        @Index(name = "idx_lar_course_type", columnList = "course_type_id"),
        @Index(name = "idx_lar_stream", columnList = "stream_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LeadAllocationRule extends BaseEntity {

    @Column(name = "rule_name", nullable = false, length = 150)
    private String ruleName;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "enabled", nullable = false)
    @Builder.Default
    private boolean enabled = true;

    @Column(name = "priority", nullable = false)
    private Integer priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 30)
    private AllocationTargetType targetType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_user_id")
    private User targetUser;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_target_users",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "user_id")
    )
    @OrderBy("createdAt ASC, id ASC")
    @Builder.Default
    private Set<User> targetUsers = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_department_id")
    private Department targetDepartment;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_target_departments",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "department_id")
    )
    @OrderBy("createdAt ASC, id ASC")
    @Builder.Default
    private Set<Department> targetDepartments = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_source_id")
    private LeadSource leadSource;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grade_id")
    private Grade grade;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_type_id")
    private CourseType courseType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stream_id")
    private Stream stream;

    public Set<User> resolveEffectiveTargetUsers() {
        Set<User> resolved = new LinkedHashSet<>();
        if (targetUsers != null) {
            for (User u : targetUsers) {
                if (u != null) resolved.add(u);
            }
        }
        if (targetUser != null) {
            resolved.add(targetUser);
        }
        return resolved;
    }

    public Set<Department> resolveEffectiveTargetDepartments() {
        Set<Department> resolved = new LinkedHashSet<>();
        if (targetDepartments != null) {
            for (Department d : targetDepartments) {
                if (d != null) resolved.add(d);
            }
        }
        if (targetDepartment != null) {
            resolved.add(targetDepartment);
        }
        return resolved;
    }

    public int getSpecificityCount() {
        int count = 0;
        if (course != null) count++;
        if (leadSource != null) count++;
        if (grade != null) count++;
        if (courseType != null) count++;
        if (stream != null) count++;
        return count;
    }
}
