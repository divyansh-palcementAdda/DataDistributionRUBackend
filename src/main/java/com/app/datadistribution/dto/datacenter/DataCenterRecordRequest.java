package com.app.datadistribution.dto.datacenter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterPhoneOwnership;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterRecordRequest {

    @Size(max = 150, message = "Student name must not exceed 150 characters")
    private String fullName;

    @Size(max = 20, message = "Student phone must not exceed 20 characters")
    private String studentPhone;

    private DataCenterPhoneOwnership phoneOwnershipType;

    @Size(max = 20, message = "Parent/guardian phone must not exceed 20 characters")
    private String parentGuardianPhone;

    @Size(max = 20, message = "Alternate phone must not exceed 20 characters")
    private String alternatePhoneNumber;

    @Email(message = "Email must be a valid email address")
    @Size(max = 120, message = "Email must not exceed 120 characters")
    private String email;

    @Size(max = 100)
    private String city;

    @Size(max = 100)
    private String state;

    @Size(max = 100)
    private String country;

    @Size(max = 500)
    private String address;

    private LocalDate dateOfBirth;

    @Size(max = 30)
    private String gender;

    @Size(max = 100)
    private String preferredStudyState;

    @Size(max = 100)
    private String preferredStudyCity;

    // Canonical Master FKs
    private UUID gradeId;
    private UUID boardId;
    private UUID streamId;
    private UUID courseTypeId;
    private UUID courseId;
    private List<UUID> interestedCourseIds;
    private UUID programId;
    private List<UUID> programIds;

    @Size(max = 150)
    private String specialization;

    @Size(max = 200)
    private String school;

    @Size(max = 100)
    private String studentCategory;

    @Size(max = 50)
    private String academicSession;

    @Size(max = 50)
    private String academicYear;

    private Integer passingYear;

    @Size(max = 100)
    private String currentAcademicStatus;

    // Source / Workflow
    private UUID sourceId;

    @Size(max = 150)
    private String collectionSource;

    @Size(max = 150)
    private String originalImportSource;

    @Size(max = 150)
    private String collectionCampaign;

    private String sourceRemarks;

    private String validationRemarks;

    private String communityRemarks;

    private String rejectionReason;

    private LocalDateTime lastContactedAt;

    private LocalDateTime nextFollowUpDate;
}
