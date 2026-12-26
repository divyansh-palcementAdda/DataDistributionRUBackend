package com.app.datadistribution.entity;

import java.util.LinkedHashSet;
import java.util.Set;

import org.hibernate.annotations.BatchSize;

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

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_courses",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "course_id")
    )
    @OrderBy("courseName ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Course> courses = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_programs",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "program_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Program> programs = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_source_id")
    private LeadSource leadSource;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_sources",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "lead_source_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<LeadSource> leadSources = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grade_id")
    private Grade grade;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_grades",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "grade_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Grade> grades = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_type_id")
    private CourseType courseType;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_course_types",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "course_type_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<CourseType> courseTypes = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_boards",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "board_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Board> boards = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stream_id")
    private Stream stream;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_allocation_rule_streams",
        joinColumns = @JoinColumn(name = "rule_id"),
        inverseJoinColumns = @JoinColumn(name = "stream_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Stream> streams = new LinkedHashSet<>();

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

    public Set<Program> resolveEffectivePrograms() {
        Set<Program> resolved = new LinkedHashSet<>();
        if (programs != null) {
            for (Program p : programs) {
                if (p != null) resolved.add(p);
            }
        }
        return resolved;
    }

    public Set<Course> resolveEffectiveCourses() {
        Set<Course> resolved = new LinkedHashSet<>();
        if (courses != null) {
            for (Course c : courses) {
                if (c != null) resolved.add(c);
            }
        }
        if (course != null) {
            resolved.add(course);
        }
        return resolved;
    }

    public Set<CourseType> resolveEffectiveCourseTypes() {
        Set<CourseType> resolved = new LinkedHashSet<>();
        if (courseTypes != null) {
            for (CourseType ct : courseTypes) {
                if (ct != null) resolved.add(ct);
            }
        }
        if (courseType != null) {
            resolved.add(courseType);
        }
        return resolved;
    }

    public Set<Board> resolveEffectiveBoards() {
        Set<Board> resolved = new LinkedHashSet<>();
        if (boards != null) {
            for (Board b : boards) {
                if (b != null) resolved.add(b);
            }
        }
        return resolved;
    }

    public Set<Stream> resolveEffectiveStreams() {
        Set<Stream> resolved = new LinkedHashSet<>();
        if (streams != null) {
            for (Stream s : streams) {
                if (s != null) resolved.add(s);
            }
        }
        if (stream != null) {
            resolved.add(stream);
        }
        return resolved;
    }

    public Set<Grade> resolveEffectiveGrades() {
        Set<Grade> resolved = new LinkedHashSet<>();
        if (grades != null) {
            for (Grade g : grades) {
                if (g != null) resolved.add(g);
            }
        }
        if (grade != null) {
            resolved.add(grade);
        }
        return resolved;
    }

    public Set<LeadSource> resolveEffectiveLeadSources() {
        Set<LeadSource> resolved = new LinkedHashSet<>();
        if (leadSources != null) {
            for (LeadSource s : leadSources) {
                if (s != null) resolved.add(s);
            }
        }
        if (leadSource != null) {
            resolved.add(leadSource);
        }
        return resolved;
    }

    public int getSpecificityCount() {
        int count = 0;
        if (!resolveEffectivePrograms().isEmpty()) count++;
        if (!resolveEffectiveCourses().isEmpty()) count++;
        if (!resolveEffectiveCourseTypes().isEmpty()) count++;
        if (!resolveEffectiveBoards().isEmpty()) count++;
        if (!resolveEffectiveStreams().isEmpty()) count++;
        if (!resolveEffectiveGrades().isEmpty()) count++;
        if (!resolveEffectiveLeadSources().isEmpty()) count++;
        return count;
    }
}
