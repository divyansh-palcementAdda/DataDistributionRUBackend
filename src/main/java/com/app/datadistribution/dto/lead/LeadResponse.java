package com.app.datadistribution.dto.lead;

import com.app.datadistribution.dto.course.CourseSummaryDTO;
import com.app.datadistribution.dto.department.DepartmentSummaryDTO;
import com.app.datadistribution.dto.user.UserSummaryResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LeadResponse {
    private UUID id;
    private String leadCode;
    private String fullName;
    private String phoneNumber;
    private String alternatePhoneNumber;
    private String email;
    private String city;
    private String state;
    private String country;
    private String preferredStudyState;
    private String preferredStudyCity;
    private Boolean planningToVisitUniversity;
    private LocalDate visitDate;
    private LocalTime visitTime;
    private String visitRemarks;
    private List<LeadSourceResponse> leadSources;
    private String sourceDetails;
    private List<CourseSummaryDTO> interestedCourses;
    private List<com.app.datadistribution.dto.course.CourseTypeResponseDTO> interestedCourseTypes;
    private com.app.datadistribution.dto.course.CourseTypeResponseDTO courseType;
    private CourseSummaryDTO course;
    private CourseSummaryDTO registeredCourse;
    private com.app.datadistribution.dto.program.ProgramSummaryDTO program;
    private List<com.app.datadistribution.dto.program.ProgramSummaryDTO> programs;
    private BoardResponse board;
    private com.app.datadistribution.dto.stream.StreamResponse stream;
    private GradeResponse grade;
    private DepartmentSummaryDTO department;
    private String remarks;
    private String latestStatusRemark;
    private String initialRemarks;
    private LeadStatusResponse currentStatus;
    private UserSummaryResponse assignedTo;
    private UserSummaryResponse createdBy;
    private boolean active;

    @JsonProperty("isAvailed")
    private boolean isAvailed;

    @JsonProperty("isAvailed")
    public boolean isAvailed() {
        return isAvailed;
    }

    @JsonProperty("isAvailed")
    public void setIsAvailed(boolean isAvailed) {
        this.isAvailed = isAvailed;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public void setAvailed(boolean availed) {
        this.isAvailed = availed;
    }

    @JsonProperty("isMultiSource")
    private boolean multiSource;

    private LocalDateTime availedAt;
    private UserSummaryResponse availedBy;
    private LocalDateTime lastContactedAt;
    private LocalDateTime nextFollowUpDate;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private com.app.datadistribution.enums.RegistrationStatus registrationStatus;
    private String enrollmentId;
    private String registrationCheckFailureReason;
    private LocalDateTime registrationCheckedAt;
    private LocalDateTime registrationApprovedAt;
    private UserSummaryResponse registrationApprovedBy;
    private Integer cmsMatchScore;
    private String cmsMatchedStudentData;

    private LeadActionEnforcementDTO actionEnforcement;

    @JsonProperty("isExistingLeadMatched")
    private Boolean isExistingLeadMatched;

    private String creationOutcome;

    @JsonProperty("autoAllocatedOnDuplicate")
    private Boolean autoAllocatedOnDuplicate;

    private String duplicateAllocationReason;

    public Boolean isExistingLeadMatched() {
        return Boolean.TRUE.equals(isExistingLeadMatched);
    }



    @JsonProperty("lastConnected")
    public LocalDateTime getLastConnected() {
        return lastContactedAt;
    }

    public void setLastConnected(LocalDateTime lastConnected) {
        this.lastContactedAt = lastConnected;
    }
}
