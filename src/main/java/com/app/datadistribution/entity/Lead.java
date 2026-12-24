package com.app.datadistribution.entity;

import com.app.datadistribution.common.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.JoinTable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "leads", indexes = {
    @Index(name = "idx_lead_assigned_to", columnList = "assigned_to_id"),
    @Index(name = "idx_lead_department", columnList = "department_id"),
    @Index(name = "idx_lead_program", columnList = "program_id"),
    @Index(name = "idx_lead_course_type", columnList = "course_type_id"),
    @Index(name = "idx_lead_status", columnList = "lead_status_id"),
    @Index(name = "idx_lead_stream", columnList = "stream_id"),
    @Index(name = "idx_lead_is_deleted", columnList = "is_deleted"),
    @Index(name = "idx_lead_created_by", columnList = "created_by_user_id"),
    @Index(name = "idx_lead_phone_number", columnList = "phone_number"),
    @Index(name = "idx_lead_email", columnList = "email"),
    @Index(name = "idx_lead_full_name", columnList = "full_name")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Lead extends BaseEntity {

    @Column(name = "lead_code", nullable = false, unique = true, length = 50)
    private String leadCode;

    @Column(name = "full_name", length = 150)
    private String fullName;

    @Column(name = "phone_number", length = 20)
    private String phoneNumber;

    @Column(name = "alternate_phone_number", length = 20)
    private String alternatePhoneNumber;

    @Column(length = 100)
    private String email;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(length = 100)
    private String country;

    @Column(name = "preferred_study_state", length = 100)
    private String preferredStudyState;

    @Column(name = "preferred_study_city", length = 100)
    private String preferredStudyCity;

    @Column(name = "planning_to_visit_university")
    @Builder.Default
    private Boolean planningToVisitUniversity = false;

    @Column(name = "visit_date")
    private LocalDate visitDate;

    @Column(name = "visit_time")
    private LocalTime visitTime;

    @Column(name = "visit_remarks", columnDefinition = "TEXT")
    private String visitRemarks;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_lead_sources",
        joinColumns = @JoinColumn(name = "lead_id"),
        inverseJoinColumns = @JoinColumn(name = "lead_source_id")
    )
    @Builder.Default
    private Set<LeadSource> leadSources = new LinkedHashSet<>();

    /**
     * Persists the chronological sequence (comma-separated UUIDs: 1st, 2nd, 3rd, ...)
     * in which LeadSource associations were added to this lead.
     */
    @Column(name = "lead_source_order", columnDefinition = "TEXT")
    private String leadSourceOrder;

    @Column(name = "source_details", length = 255)
    private String sourceDetails;


    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_interested_courses",
        joinColumns = @JoinColumn(name = "lead_id"),
        inverseJoinColumns = @JoinColumn(name = "course_id")
    )
    @Builder.Default
    private Set<Course> interestedCourses = new HashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    public Course getRegisteredCourse() {
        return this.course;
    }

    public void setRegisteredCourse(Course registeredCourse) {
        this.course = registeredCourse;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_type_id")
    private CourseType courseType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "board_id")
    private Board board;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stream_id")
    private Stream stream;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grade_id")
    private Grade grade;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id")
    private Program program;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "lead_programs",
        joinColumns = @JoinColumn(name = "lead_id"),
        inverseJoinColumns = @JoinColumn(name = "program_id")
    )
    @Builder.Default
    private Set<Program> programs = new HashSet<>();

    public Set<Program> getPrograms() {
        if (this.programs == null) {
            this.programs = new HashSet<>();
        }
        return this.programs;
    }

    public void setPrograms(Set<Program> programs) {
        this.programs = programs != null ? new HashSet<>(programs) : new HashSet<>();
        if (this.programs.isEmpty()) {
            this.program = null;
        } else {
            this.program = this.programs.iterator().next();
        }
    }

    public void setProgram(Program program) {
        this.program = program;
        if (program != null) {
            if (this.programs == null) {
                this.programs = new HashSet<>();
            }
            this.programs.add(program);
        }
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @Column(columnDefinition = "TEXT")
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_status_id")
    private LeadStatus currentStatus;

    public LeadStatus getLeadStatus() {
        return this.currentStatus;
    }

    public void setLeadStatus(LeadStatus status) {
        this.currentStatus = status;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_id")
    private User assignedTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdByUser;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "last_contacted_at")
    private LocalDateTime lastContactedAt;

    @Column(name = "next_follow_up_date")
    private LocalDateTime nextFollowUpDate;

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LeadFeedback> feedbacks = new ArrayList<>();

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LeadFollowUp> followUps = new ArrayList<>();

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LeadStatusHistory> statusHistories = new ArrayList<>();

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LeadAssignmentHistory> assignmentHistories = new ArrayList<>();

    @OneToMany(mappedBy = "lead", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LeadAvailed> availedRecords = new ArrayList<>();

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "registration_status", length = 50)
    @Builder.Default
    private com.app.datadistribution.enums.RegistrationStatus registrationStatus = com.app.datadistribution.enums.RegistrationStatus.NONE;

    @Column(name = "enrollment_id", length = 100)
    private String enrollmentId;

    @Column(name = "registration_failure_reason", columnDefinition = "TEXT")
    private String registrationCheckFailureReason;

    @Column(name = "registration_checked_at")
    private LocalDateTime registrationCheckedAt;

    @Column(name = "registration_approved_at")
    private LocalDateTime registrationApprovedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_approved_by_id")
    private User registrationApprovedByUser;

    @Column(name = "cms_match_score")
    private Integer cmsMatchScore;

    @Column(name = "cms_matched_data", columnDefinition = "TEXT")
    private String cmsMatchedStudentData;

    public boolean isMultiSource() {
        if (this.leadSources == null || this.leadSources.isEmpty()) {
            return false;
        }
        long distinctActiveSources = this.leadSources.stream()
                .filter(s -> s != null && !s.isDeleted())
                .map(LeadSource::getId)
                .distinct()
                .count();
        return distinctActiveSources > 1;
    }

    /**
     * Returns active associated LeadSources in canonical chronological order
     * (1st source first, 2nd source second, 3rd source third, ...).
     * Falls back to sourceDetails appearance order for legacy records missing leadSourceOrder.
     */
    public List<LeadSource> getOrderedLeadSources() {
        if (this.leadSources == null || this.leadSources.isEmpty()) {
            return List.of();
        }

        Map<UUID, LeadSource> activeById = new LinkedHashMap<>();
        List<LeadSource> withoutId = new ArrayList<>();
        for (LeadSource src : this.leadSources) {
            if (src == null || src.isDeleted()) {
                continue;
            }
            if (src.getId() != null) {
                activeById.putIfAbsent(src.getId(), src);
            } else {
                withoutId.add(src);
            }
        }

        List<LeadSource> ordered = new ArrayList<>(activeById.size() + withoutId.size());
        for (UUID id : parseLeadSourceOrder()) {
            LeadSource matched = activeById.remove(id);
            if (matched != null) {
                ordered.add(matched);
            }
        }

        if (!activeById.isEmpty()) {
            List<LeadSource> remaining = new ArrayList<>(activeById.values());
            if (remaining.size() > 1 && this.sourceDetails != null && !this.sourceDetails.isBlank()) {
                String detailsLower = this.sourceDetails.toLowerCase(Locale.ROOT);
                Map<UUID, Integer> initialIndex = new LinkedHashMap<>();
                for (int i = 0; i < remaining.size(); i++) {
                    initialIndex.put(remaining.get(i).getId(), i);
                }
                remaining.sort(Comparator
                        .comparingInt((LeadSource s) -> earliestSourceDetailsPosition(detailsLower, s))
                        .thenComparingInt(s -> initialIndex.getOrDefault(s.getId(), Integer.MAX_VALUE)));
            }
            ordered.addAll(remaining);
        }

        ordered.addAll(withoutId);
        return ordered;
    }

    /**
     * Backfills leadSourceOrder from currently associated sources if not yet recorded.
     */
    public void ensureLeadSourceOrderInitialized() {
        if ((this.leadSourceOrder == null || this.leadSourceOrder.isBlank())
                && this.leadSources != null && !this.leadSources.isEmpty()) {
            writeLeadSourceOrder(getOrderedLeadSources());
        }
    }

    /**
     * Records initial sources in the supplied sequence when creating a lead.
     */
    public void recordLeadSourcesInOrder(Collection<LeadSource> sourcesToRecord) {
        this.leadSourceOrder = null;
        if (sourcesToRecord == null || sourcesToRecord.isEmpty()) {
            return;
        }
        writeLeadSourceOrder(sourcesToRecord);
    }

    /**
     * Appends a newly associated source to the end of leadSources and leadSourceOrder
     * without disturbing the existing 1st -> 2nd -> 3rd sequence.
     */
    public void appendLeadSourceInOrder(LeadSource source) {
        if (source == null) {
            return;
        }
        if (this.leadSources == null) {
            this.leadSources = new LinkedHashSet<>();
        }
        ensureLeadSourceOrderInitialized();

        boolean exists = source.getId() != null
                ? this.leadSources.stream().anyMatch(s -> s != null && Objects.equals(s.getId(), source.getId()))
                : this.leadSources.contains(source);
        if (!exists) {
            this.leadSources.add(source);
        }

        if (source.getId() != null) {
            List<UUID> order = parseLeadSourceOrder();
            if (!order.contains(source.getId())) {
                order.add(source.getId());
                writeLeadSourceIds(order);
            }
        }
    }

    /**
     * Updates leadSources during an edit while preserving the chronological order
     * of previously associated sources and appending newly added sources at the end.
     */
    public void updateLeadSourcesPreservingOrder(Collection<LeadSource> targetSources) {
        ensureLeadSourceOrderInitialized();
        if (targetSources == null || targetSources.isEmpty()) {
            this.leadSources = new LinkedHashSet<>();
            this.leadSourceOrder = null;
            return;
        }

        Map<UUID, LeadSource> targetById = new LinkedHashMap<>();
        List<LeadSource> withoutId = new ArrayList<>();
        for (LeadSource src : targetSources) {
            if (src == null || src.isDeleted()) {
                continue;
            }
            if (src.getId() != null) {
                targetById.putIfAbsent(src.getId(), src);
            } else {
                withoutId.add(src);
            }
        }

        List<UUID> updatedOrder = new ArrayList<>();
        Set<LeadSource> orderedSet = new LinkedHashSet<>();

        for (UUID existingId : parseLeadSourceOrder()) {
            LeadSource retained = targetById.remove(existingId);
            if (retained != null) {
                orderedSet.add(retained);
                updatedOrder.add(existingId);
            }
        }

        for (LeadSource added : targetById.values()) {
            orderedSet.add(added);
            updatedOrder.add(added.getId());
        }
        orderedSet.addAll(withoutId);

        this.leadSources = orderedSet;
        writeLeadSourceIds(updatedOrder);
    }

    private List<UUID> parseLeadSourceOrder() {
        List<UUID> ids = new ArrayList<>();
        if (this.leadSourceOrder == null || this.leadSourceOrder.isBlank()) {
            return ids;
        }
        for (String token : this.leadSourceOrder.split(",")) {
            String trimmed = token != null ? token.trim() : "";
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                UUID id = UUID.fromString(trimmed);
                if (!ids.contains(id)) {
                    ids.add(id);
                }
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed historical tokens safely
            }
        }
        return ids;
    }

    private void writeLeadSourceOrder(Collection<LeadSource> orderedSources) {
        List<UUID> ids = new ArrayList<>();
        if (orderedSources != null) {
            for (LeadSource src : orderedSources) {
                if (src != null && src.getId() != null && !ids.contains(src.getId())) {
                    ids.add(src.getId());
                }
            }
        }
        writeLeadSourceIds(ids);
    }

    private void writeLeadSourceIds(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            this.leadSourceOrder = null;
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ids.get(i));
        }
        this.leadSourceOrder = sb.toString();
    }

    private static int earliestSourceDetailsPosition(String detailsLower, LeadSource source) {
        int earliest = Integer.MAX_VALUE;
        if (source.getName() != null && source.getName().trim().length() >= 2) {
            int idx = detailsLower.indexOf(source.getName().trim().toLowerCase(Locale.ROOT));
            if (idx >= 0) {
                earliest = Math.min(earliest, idx);
            }
        }
        if (source.getCode() != null && source.getCode().trim().length() >= 2) {
            String codeLower = source.getCode().trim().toLowerCase(Locale.ROOT);
            int idx = detailsLower.indexOf(codeLower);
            if (idx >= 0) {
                earliest = Math.min(earliest, idx);
            }
            String spaced = codeLower.replace('_', ' ');
            int spacedIdx = detailsLower.indexOf(spaced);
            if (spacedIdx >= 0) {
                earliest = Math.min(earliest, spacedIdx);
            }
        }
        return earliest;
    }
}
