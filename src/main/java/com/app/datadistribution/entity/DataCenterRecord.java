package com.app.datadistribution.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.BatchSize;

import com.app.datadistribution.common.BaseEntity;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterPhoneOwnership;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;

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
    name = "data_center_records",
    indexes = {
        @Index(name = "idx_dc_stage", columnList = "current_stage, is_deleted"),
        @Index(name = "idx_dc_validation_status", columnList = "validation_status, is_deleted"),
        @Index(name = "idx_dc_community_status", columnList = "community_status, is_deleted"),
        @Index(name = "idx_dc_batch", columnList = "import_batch_id"),
        @Index(name = "idx_dc_collected_by", columnList = "collected_by_user_id"),
        @Index(name = "idx_dc_assigned_user", columnList = "current_assigned_user_id"),
        @Index(name = "idx_dc_created_at", columnList = "created_at"),
        @Index(name = "idx_dc_transferred", columnList = "transferred_to_lead, is_deleted")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterRecord extends BaseEntity {

    @Column(name = "record_code", nullable = false, unique = true, length = 60)
    private String recordCode;

    // Student Basic Information
    @Column(name = "full_name", length = 150)
    private String fullName;

    @Column(name = "student_phone", nullable = false, length = 20)
    private String studentPhone;

    @Column(name = "normalized_phone", nullable = false, unique = true, length = 20)
    private String normalizedPhone;

    @Column(name = "original_collected_phone", length = 20)
    private String originalCollectedPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "phone_ownership_type", nullable = false, length = 30)
    @Builder.Default
    private DataCenterPhoneOwnership phoneOwnershipType = DataCenterPhoneOwnership.UNKNOWN;

    @Column(name = "parent_guardian_phone", length = 20)
    private String parentGuardianPhone;

    @Column(name = "alternate_phone_number", length = 20)
    private String alternatePhoneNumber;

    @Column(name = "email", length = 120)
    private String email;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "country", length = 100)
    private String country;

    @Column(name = "address", length = 500)
    private String address;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "gender", length = 30)
    private String gender;

    @Column(name = "preferred_study_state", length = 100)
    private String preferredStudyState;

    @Column(name = "preferred_study_city", length = 100)
    private String preferredStudyCity;

    // Academic Information (Canonical master references)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "grade_id")
    private Grade grade;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "board_id")
    private Board board;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stream_id")
    private Stream stream;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_type_id")
    private CourseType courseType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "data_center_record_interested_courses",
        joinColumns = @JoinColumn(name = "record_id"),
        inverseJoinColumns = @JoinColumn(name = "course_id")
    )
    @OrderBy("courseName ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Course> interestedCourses = new LinkedHashSet<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "program_id")
    private Program program;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "data_center_record_programs",
        joinColumns = @JoinColumn(name = "record_id"),
        inverseJoinColumns = @JoinColumn(name = "program_id")
    )
    @OrderBy("name ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private Set<Program> programs = new LinkedHashSet<>();

    @Column(name = "specialization", length = 150)
    private String specialization;

    @Column(name = "school", length = 200)
    private String school;

    @Column(name = "student_category", length = 100)
    private String studentCategory;

    @Column(name = "academic_session", length = 50)
    private String academicSession;

    @Column(name = "academic_year", length = 50)
    private String academicYear;

    @Column(name = "passing_year")
    private Integer passingYear;

    @Column(name = "current_academic_status", length = 100)
    private String currentAcademicStatus;

    // Source & Ownership Metadata
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id")
    private LeadSource source;

    @Column(name = "collection_source", length = 150)
    private String collectionSource;

    @Column(name = "original_import_source", length = 150)
    private String originalImportSource;

    @Column(name = "collection_campaign", length = 150)
    private String collectionCampaign;

    @Column(name = "source_remarks", columnDefinition = "TEXT")
    private String sourceRemarks;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "import_batch_id")
    private DataCenterImportBatch importBatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "collected_by_user_id")
    private User collectedByUser;

    @Column(name = "collected_at")
    private LocalDateTime collectedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validated_by_user_id")
    private User validatedByUser;

    @Column(name = "validated_at")
    private LocalDateTime validatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "community_owner_user_id")
    private User communityOwnerUser;

    @Column(name = "community_updated_at")
    private LocalDateTime communityUpdatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_assigned_user_id")
    private User currentAssignedUser;

    // Workflow Information
    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", nullable = false, length = 30)
    @Builder.Default
    private DataCenterStage currentStage = DataCenterStage.COLLECTED;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false, length = 30)
    @Builder.Default
    private DataCenterValidationStatus validationStatus = DataCenterValidationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "community_status", nullable = false, length = 30)
    @Builder.Default
    private DataCenterCommunityStatus communityStatus = DataCenterCommunityStatus.NOT_STARTED;

    @Column(name = "rejection_reason", length = 255)
    private String rejectionReason;

    @Column(name = "validation_remarks", columnDefinition = "TEXT")
    private String validationRemarks;

    @Column(name = "community_remarks", columnDefinition = "TEXT")
    private String communityRemarks;

    @Column(name = "last_contacted_at")
    private LocalDateTime lastContactedAt;

    @Column(name = "next_follow_up_date")
    private LocalDateTime nextFollowUpDate;

    // Lead Transfer Tracking
    @Column(name = "transferred_to_lead", nullable = false)
    @Builder.Default
    private boolean transferredToLead = false;

    @Column(name = "transferred_lead_id")
    private UUID transferredLeadId;

    @Column(name = "transferred_lead_code", length = 60)
    private String transferredLeadCode;

    @Column(name = "transferred_at")
    private LocalDateTime transferredAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transferred_by_user_id")
    private User transferredByUser;
}
