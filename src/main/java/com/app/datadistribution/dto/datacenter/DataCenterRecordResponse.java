package com.app.datadistribution.dto.datacenter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterPhoneOwnership;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterRecordResponse {

    private UUID id;
    private String recordCode;

    // Student Basic Info
    private String fullName;
    private String studentPhone;
    private String normalizedPhone;
    private String originalCollectedPhone;
    private DataCenterPhoneOwnership phoneOwnershipType;
    private String parentGuardianPhone;
    private String alternatePhoneNumber;
    private String email;
    private String city;
    private String state;
    private String country;
    private String address;
    private LocalDate dateOfBirth;
    private String gender;
    private String preferredStudyState;
    private String preferredStudyCity;

    // Academic Info
    private MasterRef grade;
    private MasterRef board;
    private MasterRef stream;
    private MasterRef courseType;
    private MasterRef course;
    private List<MasterRef> interestedCourses;
    private MasterRef program;
    private List<MasterRef> programs;
    private String specialization;
    private String school;
    private String studentCategory;
    private String academicSession;
    private String academicYear;
    private Integer passingYear;
    private String currentAcademicStatus;

    // Source & Ownership
    private MasterRef source;
    private String collectionSource;
    private String originalImportSource;
    private String collectionCampaign;
    private String sourceRemarks;
    private UUID importBatchId;
    private String importBatchCode;
    private UserRef collectedByUser;
    private LocalDateTime collectedAt;
    private UserRef validatedByUser;
    private LocalDateTime validatedAt;
    private UserRef communityOwnerUser;
    private LocalDateTime communityUpdatedAt;
    private UserRef currentAssignedUser;

    // Workflow
    private DataCenterStage currentStage;
    private DataCenterValidationStatus validationStatus;
    private DataCenterCommunityStatus communityStatus;
    private String rejectionReason;
    private String validationRemarks;
    private String communityRemarks;
    private LocalDateTime lastContactedAt;
    private LocalDateTime nextFollowUpDate;

    // Lead Transfer
    private boolean transferredToLead;
    private UUID transferredLeadId;
    private String transferredLeadCode;
    private LocalDateTime transferredAt;
    private UserRef transferredByUser;

    // Audit timestamps
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterRef {
        private UUID id;
        private String name;
        private String code;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserRef {
        private UUID id;
        private String name;
        private String username;
    }
}
