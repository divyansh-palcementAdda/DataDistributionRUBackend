package com.app.datadistribution.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.app.datadistribution.dto.course.CourseSummaryDTO;
import com.app.datadistribution.dto.department.DepartmentSummaryDTO;
import com.app.datadistribution.dto.feedback.FeedbackResponseDTO;
import com.app.datadistribution.dto.followup.FollowUpResponseDTO;
import com.app.datadistribution.dto.lead.BoardRequest;
import com.app.datadistribution.dto.lead.BoardResponse;
import com.app.datadistribution.dto.lead.GradeRequest;
import com.app.datadistribution.dto.lead.GradeResponse;
import com.app.datadistribution.dto.lead.LeadAssignmentHistoryResponse;
import com.app.datadistribution.dto.lead.LeadAvailedResponse;
import com.app.datadistribution.dto.lead.LeadFeedbackResponse;
import com.app.datadistribution.dto.lead.LeadFollowUpResponse;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.dto.lead.LeadSourceRequest;
import com.app.datadistribution.dto.lead.LeadSourceResponse;
import com.app.datadistribution.dto.lead.LeadStatusHistoryResponse;
import com.app.datadistribution.dto.lead.LeadStatusRequest;
import com.app.datadistribution.dto.lead.LeadStatusResponse;
import com.app.datadistribution.dto.stream.StreamRequest;
import com.app.datadistribution.dto.stream.StreamResponse;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadAssignmentHistory;
import com.app.datadistribution.entity.LeadAvailed;
import com.app.datadistribution.entity.LeadFeedback;
import com.app.datadistribution.entity.LeadFollowUp;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.LeadStatusHistory;
import com.app.datadistribution.entity.Stream;

@Mapper(componentModel = "spring", uses = {UserMapper.class}, builder = @org.mapstruct.Builder(disableBuilder = true))
public interface LeadMapper {


    // --- Board ---
    BoardResponse toDto(Board board);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    Board toEntity(BoardRequest dto);

    // --- Stream ---
    StreamResponse toDto(Stream stream);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    Stream toEntity(StreamRequest dto);

    // --- Grade ---
    GradeResponse toDto(Grade grade);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    Grade toEntity(GradeRequest dto);

    // --- LeadStatus ---
    LeadStatusResponse toDto(LeadStatus status);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    LeadStatus toEntity(LeadStatusRequest dto);

    // --- LeadSource ---
    LeadSourceResponse toDto(LeadSource source);
    
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    LeadSource toEntity(LeadSourceRequest dto);

    // --- Lead ---
    default LeadResponse toDto(Lead lead) {
        if (lead == null) return null;

        List<CourseSummaryDTO> interestedCoursesDtos = null;
        List<com.app.datadistribution.dto.course.CourseTypeResponseDTO> interestedCourseTypesDtos = null;

        if (lead.getInterestedCourses() != null && !lead.getInterestedCourses().isEmpty()) {
            interestedCoursesDtos = lead.getInterestedCourses().stream()
                    .filter(c -> !c.isDeleted())
                    .map(this::mapCourse)
                    .collect(java.util.stream.Collectors.toList());

            interestedCourseTypesDtos = lead.getInterestedCourses().stream()
                    .filter(c -> !c.isDeleted() && c.getCourseType() != null && !c.getCourseType().isDeleted())
                    .map(Course::getCourseType)
                    .distinct()
                    .map(ct -> com.app.datadistribution.dto.course.CourseTypeResponseDTO.builder()
                            .id(ct.getId())
                            .name(ct.getName())
                            .description(ct.getDescription())
                            .status(ct.getStatus())
                            .createdAt(ct.getCreatedAt())
                            .updatedAt(ct.getUpdatedAt())
                            .build())
                    .collect(java.util.stream.Collectors.toList());
        }

        CourseSummaryDTO registeredCourseDto = mapCourse(lead.getCourse());

        List<LeadSourceResponse> leadSourcesDtos = null;
        if (lead.getLeadSources() != null) {
            leadSourcesDtos = lead.getOrderedLeadSources().stream()
                    .map(this::toDto)
                    .collect(java.util.stream.Collectors.toList());
        }

        DepartmentSummaryDTO departmentDto = null;
        if (lead.getDepartment() != null && !lead.getDepartment().isDeleted()) {
            departmentDto = DepartmentSummaryDTO.builder()
                    .id(lead.getDepartment().getId())
                    .name(lead.getDepartment().getName())
                    .code(lead.getDepartment().getCode())
                    .build();
        }

        com.app.datadistribution.dto.program.ProgramSummaryDTO programDto = null;
        if (lead.getProgram() != null && !lead.getProgram().isDeleted()) {
            programDto = com.app.datadistribution.dto.program.ProgramSummaryDTO.builder()
                    .id(lead.getProgram().getId())
                    .name(lead.getProgram().getName())
                    .code(lead.getProgram().getCode())
                    .status(lead.getProgram().getStatus())
                    .build();
        }

        List<com.app.datadistribution.dto.program.ProgramSummaryDTO> programsDtos = null;
        if (lead.getPrograms() != null && !lead.getPrograms().isEmpty()) {
            programsDtos = lead.getPrograms().stream()
                    .filter(p -> p != null && !p.isDeleted())
                    .map(p -> com.app.datadistribution.dto.program.ProgramSummaryDTO.builder()
                            .id(p.getId())
                            .name(p.getName())
                            .code(p.getCode())
                            .status(p.getStatus())
                            .build())
                    .collect(java.util.stream.Collectors.toList());
        } else if (programDto != null) {
            programsDtos = java.util.List.of(programDto);
        }

        if (programDto == null && programsDtos != null && !programsDtos.isEmpty()) {
            programDto = programsDtos.get(0);
        }

        UserMapper userMapper = org.mapstruct.factory.Mappers.getMapper(UserMapper.class);

        boolean isAvailed = false;
        java.time.LocalDateTime availedAt = null;
        com.app.datadistribution.dto.user.UserSummaryResponse availedBy = null;

        if (lead.getAssignedTo() != null && lead.getAvailedRecords() != null && !lead.getAvailedRecords().isEmpty()) {
            java.util.UUID assignedUserId = lead.getAssignedTo().getId();
            for (com.app.datadistribution.entity.LeadAvailed la : lead.getAvailedRecords()) {
                if (!la.isDeleted() && la.getAvailedByUser() != null && assignedUserId.equals(la.getAvailedByUser().getId())) {
                    isAvailed = true;
                    availedAt = la.getAvailedAt();
                    availedBy = userMapper.toSummaryDto(la.getAvailedByUser());
                    break;
                }
            }
        }

        com.app.datadistribution.dto.course.CourseTypeResponseDTO courseTypeDto = null;
        com.app.datadistribution.entity.CourseType ctEntity = lead.getCourseType();
        if (ctEntity == null && lead.getCourse() != null && lead.getCourse().getCourseType() != null) {
            ctEntity = lead.getCourse().getCourseType();
        }
        if (ctEntity != null && !ctEntity.isDeleted()) {
            courseTypeDto = com.app.datadistribution.dto.course.CourseTypeResponseDTO.builder()
                    .id(ctEntity.getId())
                    .name(ctEntity.getName())
                    .description(ctEntity.getDescription())
                    .status(ctEntity.getStatus())
                    .createdAt(ctEntity.getCreatedAt())
                    .updatedAt(ctEntity.getUpdatedAt())
                    .build();
        }

        return LeadResponse.builder()
                .id(lead.getId())
                .leadCode(lead.getLeadCode())
                .fullName(lead.getFullName())
                .phoneNumber(lead.getPhoneNumber())
                .alternatePhoneNumber(lead.getAlternatePhoneNumber())
                .email(lead.getEmail())
                .city(lead.getCity())
                .state(lead.getState())
                .country(lead.getCountry())
                .preferredStudyState(lead.getPreferredStudyState())
                .preferredStudyCity(lead.getPreferredStudyCity())
                .planningToVisitUniversity(lead.getPlanningToVisitUniversity())
                .visitDate(lead.getVisitDate())
                .visitTime(lead.getVisitTime())
                .visitRemarks(lead.getVisitRemarks())
                .leadSources(leadSourcesDtos)
                .sourceDetails(lead.getSourceDetails())
                .interestedCourses(interestedCoursesDtos)
                .interestedCourseTypes(interestedCourseTypesDtos)
                .courseType(courseTypeDto)
                .course(registeredCourseDto)
                .registeredCourse(registeredCourseDto)
                .program(programDto)
                .programs(programsDtos)
                .board(toDto(lead.getBoard()))
                .stream(toDto(lead.getStream()))
                .grade(toDto(lead.getGrade()))
                .department(departmentDto)
                .remarks(lead.getRemarks())
                .latestStatusRemark(lead.getRemarks())
                .initialRemarks(lead.getRemarks())
                .currentStatus(toDto(lead.getCurrentStatus()))
                .assignedTo(userMapper.toSummaryDto(lead.getAssignedTo()))
                .createdBy(userMapper.toSummaryDto(lead.getCreatedByUser()))
                .active(lead.isActive())
                .isAvailed(isAvailed)
                .multiSource(lead.isMultiSource())
                .availedAt(availedAt)
                .availedBy(availedBy)
                .lastContactedAt(lead.getLastContactedAt())
                .nextFollowUpDate(lead.getNextFollowUpDate())
                .createdAt(lead.getCreatedAt())
                .updatedAt(lead.getUpdatedAt())
                .registrationStatus(lead.getRegistrationStatus())
                .enrollmentId(lead.getEnrollmentId())
                .registrationCheckFailureReason(lead.getRegistrationCheckFailureReason())
                .registrationCheckedAt(lead.getRegistrationCheckedAt())
                .registrationApprovedAt(lead.getRegistrationApprovedAt())
                .registrationApprovedBy(userMapper.toSummaryDto(lead.getRegistrationApprovedByUser()))
                .cmsMatchScore(lead.getCmsMatchScore())
                .cmsMatchedStudentData(lead.getCmsMatchedStudentData())
                .build();
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "deleted", ignore = true)
    @Mapping(target = "leadSources", ignore = true)
    @Mapping(target = "leadSourceOrder", ignore = true)
    @Mapping(target = "orderedLeadSources", ignore = true)
    @Mapping(target = "interestedCourses", ignore = true)
    @Mapping(target = "currentStatus", ignore = true)
    @Mapping(target = "board", ignore = true)
    @Mapping(target = "stream", ignore = true)
    @Mapping(target = "grade", ignore = true)
    @Mapping(target = "program", ignore = true)
    @Mapping(target = "programs", ignore = true)
    @Mapping(target = "department", ignore = true)
    @Mapping(target = "assignedTo", ignore = true)
    @Mapping(target = "createdByUser", ignore = true)
    @Mapping(target = "feedbacks", ignore = true)
    @Mapping(target = "followUps", ignore = true)
    @Mapping(target = "statusHistories", ignore = true)
    @Mapping(target = "assignmentHistories", ignore = true)
    @Mapping(target = "availedRecords", ignore = true)
    Lead toEntity(LeadRequest dto);

    // --- LeadFeedback ---
    @Mapping(source = "createdByUser", target = "createdBy")
    LeadFeedbackResponse toDto(LeadFeedback feedback);

    // --- LeadStatusHistory ---
    @Mapping(source = "changedByUser", target = "changedBy")
    @Mapping(source = "createdAt", target = "changedAt")
    @Mapping(source = "lead.id", target = "leadId")
    @Mapping(source = "lead.leadCode", target = "leadCode")
    LeadStatusHistoryResponse toDto(LeadStatusHistory history);

    // --- LeadAssignmentHistory ---
    @Mapping(source = "changedByUser", target = "changedBy")
    @Mapping(source = "createdAt", target = "changedAt")
    LeadAssignmentHistoryResponse toDto(LeadAssignmentHistory history);

    // --- LeadFollowUp ---
    @Mapping(source = "createdByUser", target = "createdBy")
    @Mapping(source = "lead.id", target = "leadId")
    LeadFollowUpResponse toDto(LeadFollowUp followUp);

    default CourseSummaryDTO mapCourse(Course course) {
        if (course == null) {
            return null;
        }
        com.app.datadistribution.dto.course.CourseTypeResponseDTO typeDto = null;
        if (course.getCourseType() != null) {
            typeDto = com.app.datadistribution.dto.course.CourseTypeResponseDTO.builder()
                    .id(course.getCourseType().getId())
                    .name(course.getCourseType().getName())
                    .description(course.getCourseType().getDescription())
                    .status(course.getCourseType().getStatus())
                    .createdAt(course.getCourseType().getCreatedAt())
                    .updatedAt(course.getCourseType().getUpdatedAt())
                    .build();
        }
        return CourseSummaryDTO.builder()
                .id(course.getId())
                .courseName(course.getCourseName())
                .courseCode(course.getCourseCode())
                .status(course.getStatus())
                .courseType(typeDto)
                .build();
    }

    // --- FollowUpResponseDTO ---
    @Mapping(source = "createdByUser", target = "createdBy")
    @Mapping(source = "assignedTo", target = "assignedTo")
    @Mapping(source = "lead.id", target = "leadId")
    @Mapping(source = "lead.leadCode", target = "leadCode")
    @Mapping(source = "lead.fullName", target = "leadFullName")
    @Mapping(source = "lead.currentStatus", target = "leadStatus")
    @Mapping(source = "lead.assignedTo.id", target = "leadAssignedToId")
    FollowUpResponseDTO toFollowUpResponseDto(LeadFollowUp followUp);

    // --- FeedbackResponseDTO ---
    @Mapping(source = "createdByUser", target = "createdBy")
    @Mapping(source = "lead.id", target = "leadId")
    @Mapping(source = "lead.leadCode", target = "leadCode")
    @Mapping(source = "lead.fullName", target = "leadFullName")
    FeedbackResponseDTO toFeedbackResponseDto(LeadFeedback feedback);

    // --- LeadAvailed ---
    @Mapping(source = "availedByUser", target = "availedBy")
    @Mapping(source = "lead.id", target = "leadId")
    @Mapping(source = "lead.leadCode", target = "leadCode")
    @Mapping(target = "availed", constant = "true")
    LeadAvailedResponse toDto(LeadAvailed availed);
}
