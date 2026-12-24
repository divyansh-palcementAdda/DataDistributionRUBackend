package com.app.datadistribution.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.common.PageRequestDTO;
import com.app.datadistribution.dto.lead.LeadAvailedResponse;
import com.app.datadistribution.dto.lead.LeadPageResponse;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.dto.lead.LeadSourceStatsResponse;
import com.app.datadistribution.dto.lead.LeadStatusChangeRequest;
import com.app.datadistribution.dto.lead.LeadStatusHistoryPageResponse;
import com.app.datadistribution.dto.lead.LeadStatusHistoryResponse;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.LeadAssignmentHistory;
import com.app.datadistribution.entity.LeadAvailed;
import com.app.datadistribution.entity.LeadFeedback;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.LeadStatusHistory;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.RoleType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.mapper.UserMapper;
import com.app.datadistribution.repository.BoardRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.DepartmentRepository;
import com.app.datadistribution.repository.GradeRepository;
import com.app.datadistribution.repository.LeadAssignmentHistoryRepository;
import com.app.datadistribution.repository.LeadAvailedRepository;
import com.app.datadistribution.repository.LeadFeedbackRepository;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.LeadStatusHistoryRepository;
import com.app.datadistribution.repository.LeadStatusRepository;
import com.app.datadistribution.repository.StreamRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.repository.specification.LeadFilterSpecification;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;
import com.app.datadistribution.service.interfaces.ILeadService;
import com.app.datadistribution.service.interfaces.IUserDataScopeService;
import com.app.datadistribution.service.util.LeadDepartmentResolver;

import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeadServiceImpl implements ILeadService {

    private final LeadRepository leadRepository;
    private final LeadSourceRepository leadSourceRepository;
    private final LeadStatusRepository leadStatusRepository;
    private final BoardRepository boardRepository;
    private final StreamRepository streamRepository;
    private final GradeRepository gradeRepository;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final LeadStatusHistoryRepository leadStatusHistoryRepository;
    private final LeadFeedbackRepository leadFeedbackRepository;
    private final LeadAvailedRepository leadAvailedRepository;
    private final LeadAssignmentHistoryRepository leadAssignmentHistoryRepository;
    private final CourseRepository courseRepository;
    private final com.app.datadistribution.repository.ProgramRepository programRepository;
    private final com.app.datadistribution.service.util.ProgramCourseResolver programCourseResolver;
    private final com.app.datadistribution.service.util.LeadAcademicResolver leadAcademicResolver;
    private final IUserDataScopeService dataScopeService;
    private final ILeadDataScopeService leadDataScopeService;
    private final com.app.datadistribution.service.interfaces.ILeadStatusTransitionService leadStatusTransitionService;
    private final com.app.datadistribution.integration.cms.service.IStudentVerificationService studentVerificationService;
    private final com.app.datadistribution.service.interfaces.ILocationService locationService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.app.datadistribution.service.interfaces.ILeadFieldSecurityService leadFieldSecurityService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.app.datadistribution.service.interfaces.ILeadActionEnforcementService leadActionEnforcementService;
    private final LeadMapper leadMapper;
    private final jakarta.persistence.EntityManager entityManager;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.context.ApplicationEventPublisher eventPublisher;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.app.datadistribution.service.interfaces.ILeadDeduplicationService deduplicationService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.app.datadistribution.service.interfaces.ILeadAssignmentService leadAssignmentService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.app.datadistribution.service.interfaces.ILeadAllocationRuleEngineService leadAllocationRuleEngineService;

    public void setLeadFieldSecurityService(
            com.app.datadistribution.service.interfaces.ILeadFieldSecurityService leadFieldSecurityService) {
        this.leadFieldSecurityService = leadFieldSecurityService;
    }

    public void setLeadDeduplicationService(
            com.app.datadistribution.service.interfaces.ILeadDeduplicationService deduplicationService) {
        this.deduplicationService = deduplicationService;
    }

    public void setLeadAssignmentService(
            com.app.datadistribution.service.interfaces.ILeadAssignmentService leadAssignmentService) {
        this.leadAssignmentService = leadAssignmentService;
    }

    public void setLeadAllocationRuleEngineService(
            com.app.datadistribution.service.interfaces.ILeadAllocationRuleEngineService leadAllocationRuleEngineService) {
        this.leadAllocationRuleEngineService = leadAllocationRuleEngineService;
    }

    private static final Set<String> ALLOWED_LEAD_SORT_FIELDS = Set.of(
            "id", "leadCode", "fullName", "phoneNumber", "email", "city", "state", "country",
            "currentStatus", "createdAt", "updatedAt", "lastContactedAt", "nextFollowUpDate");

    @Override
    @Transactional
    public LeadResponse create(LeadRequest request) throws BadRequestException, UnauthorizedException {
        User currentUser = getCurrentUserEntity();
        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();

        Set<LeadSource> sources = resolveLeadSources(request.getLeadSourceIds());
        Set<Course> interestedCourses = resolveCourses(request.getInterestedCourseIds());

        User assignedTo = null;
        if (dataScope.isSelfScope()) {
            // BUSINESS RULE: Counselor-created leads are always auto-assigned to the
            // creator.
            // The request's assignedToUserId is ignored to prevent unassigned leads
            // from entering the pool.
            assignedTo = currentUser;
        } else if (request.getAssignedToUserId() != null) {
            assignedTo = userRepository.findById(request.getAssignedToUserId())
                    .filter(u -> !u.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "User not found with id: " + request.getAssignedToUserId()));
        }

        Department department = null;
        if (request.getDepartmentId() != null) {
            department = departmentRepository.findById(request.getDepartmentId())
                    .filter(d -> !d.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "Department not found with id: " + request.getDepartmentId()));
        }

        if (assignedTo != null && department != null) {
            validateLeadAssignmentDepartment(assignedTo, department);
        }

        if (dataScope.isDepartmentScope()) {
            if (department != null && dataScope.getDepartmentIds() != null
                    && !dataScope.getDepartmentIds().contains(department.getId())) {
                throw new BadRequestException("HOD can only create leads within their assigned department(s).");
            }
            if (assignedTo != null && dataScope.getDepartmentUserIds() != null
                    && !dataScope.getDepartmentUserIds().contains(assignedTo.getId())) {
                throw new BadRequestException("HOD can only assign leads to members of their assigned department(s).");
            }
        }

        // Synchronize Department with assigned user (Source of Truth)
        department = LeadDepartmentResolver.resolveDepartmentForUser(assignedTo, department);

        String leadCode = request.getLeadCode();
        if (leadCode == null || leadCode.isBlank()) {
            leadCode = "LEAD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } else if (leadRepository.existsByLeadCode(leadCode)) {
            throw new BadRequestException("Lead code already exists: " + leadCode);
        }

        UUID regCourseId = request.getRegisteredCourseId() != null ? request.getRegisteredCourseId()
                : request.getCourseId();

        // Canonical Lead Academic Resolution (Course <-> Program <-> Course Type)
        com.app.datadistribution.service.dto.LeadAcademicResolutionResult academicResult = leadAcademicResolver
                .resolveLeadAcademicMappings(
                        request.getProgramIds(), regCourseId, request.getInterestedCourseIds(),
                        request.getCourseTypeId());
        Set<Program> programs = academicResult.getPrograms();
        Program program = academicResult.getProgram();
        Course course = academicResult.getCourse();
        CourseType courseType = academicResult.getCourseType();
        Set<Course> finalInterestedCourses = academicResult.getInterestedCourses();
        if (interestedCourses != null) {
            finalInterestedCourses.addAll(interestedCourses);
        }

        // Canonical Lead Deduplication Check (Rules A through F) & Unallocated Duplicate Auto-Allocation
        if (deduplicationService != null) {
            LeadSource primarySource = sources.isEmpty() ? null : sources.iterator().next();
            String normPhone = deduplicationService.normalizePhone(request.getPhoneNumber());

            LeadResponse matchedResponse;
            try {
                matchedResponse = deduplicationService.executeWithPhoneLock(normPhone, () -> {
                    try {
                        com.app.datadistribution.dto.lead.LeadMatchResult matchResult = deduplicationService.matchLead(
                                request.getFullName(),
                                request.getPhoneNumber(),
                                request.getEmail(),
                                primarySource,
                                finalInterestedCourses,
                                programs);

                        if (matchResult == null || !matchResult.isMatched()) {
                            return null;
                        }

                        Lead matchedLead = matchResult.getMatchedLead();
                        log.info("Manual lead creation matched existing lead {}: {} (status: {}, currentAssignee: {})",
                                matchedLead.getLeadCode(), matchedLead.getFullName(), matchResult.getStatus(),
                                matchedLead.getAssignedTo() != null ? matchedLead.getAssignedTo().getUsername() : "UNALLOCATED");

                        boolean autoAllocated = false;
                        String duplicateAllocationReason = null;
                        Lead effectiveLead = matchedLead;

                        boolean isAdminCreator = isAdminOrSuperAdminCreator(currentUser, dataScope);
                        LeadStatus matchedStatus = matchedLead.getCurrentStatus();
                        boolean followUpStatus = isFollowUpLeadStatus(matchedStatus);
                        boolean standardEligibleStatus = isEligibleStatusForDuplicateAutoAllocation(matchedStatus);

                        if (matchResult.isAmbiguous()) {
                            duplicateAllocationReason = "Multiple ambiguous duplicate candidates detected; existing resolution preserved";
                            log.info("Skipping duplicate auto-allocation for {}: {}", matchedLead.getLeadCode(), duplicateAllocationReason);
                        } else if (isAdminCreator) {
                            duplicateAllocationReason = "Duplicate auto-allocation and auto-switching are disabled for Admin and Super Admin users";
                            log.info("Skipping duplicate auto-allocation/switching for {}: creator {} is Admin/Super Admin",
                                    matchedLead.getLeadCode(), currentUser != null ? currentUser.getUsername() : "UNKNOWN");
                        } else if (currentUser == null || currentUser.isDeleted() || !currentUser.isActive()) {
                            duplicateAllocationReason = "No active authenticated user available for auto-allocation";
                        } else if (!followUpStatus && matchedLead.getAssignedTo() != null) {
                            duplicateAllocationReason = "Existing lead is already allocated";
                        } else if (!followUpStatus && !standardEligibleStatus) {
                            String statusCode = matchedStatus != null ? matchedStatus.getCode() : "NONE";
                            duplicateAllocationReason = "Existing lead status '" + statusCode + "' is not eligible for duplicate auto-allocation";
                        } else if (matchedLead.getAssignedTo() != null
                                && matchedLead.getAssignedTo().getId().equals(currentUser.getId())) {
                            duplicateAllocationReason = "Existing lead is already assigned to you";
                        } else if (leadAssignmentService != null) {
                            com.app.datadistribution.dto.lead.DuplicateAllocationResult allocResult =
                                    leadAssignmentService.allocateDuplicateLeadToCreator(
                                            matchedLead.getId(),
                                            currentUser,
                                            followUpStatus
                                                    ? LeadAssignmentServiceImpl.DUPLICATE_FOLLOWUP_AUTO_SWITCH_REASON
                                                    : LeadAssignmentServiceImpl.DUPLICATE_AUTO_ALLOCATION_REASON);
                            if (allocResult != null) {
                                autoAllocated = allocResult.isAllocated();
                                duplicateAllocationReason = allocResult.getReason();
                                if (allocResult.getLead() != null) {
                                    effectiveLead = allocResult.getLead();
                                }
                            }
                        }

                        leadDataScopeService.validateLeadWriteAccess(effectiveLead, dataScope);

                        Lead enrichedLead = deduplicationService.enrichAndSaveMatchedLead(
                                effectiveLead,
                                request,
                                matchResult,
                                currentUser,
                                "Manual lead entry enquiry");

                        LeadResponse responseDto = leadMapper.toDto(enrichedLead);
                        responseDto.setMultiSource(enrichedLead.isMultiSource());
                        responseDto.setIsExistingLeadMatched(true);
                        responseDto.setCreationOutcome("MATCHED");
                        responseDto.setAutoAllocatedOnDuplicate(autoAllocated);
                        responseDto.setDuplicateAllocationReason(duplicateAllocationReason);

                        if (leadFieldSecurityService != null) {
                            return leadFieldSecurityService.sanitizeResponse(responseDto);
                        }
                        return responseDto;
                    } catch (BadRequestException | UnauthorizedException ex) {
                        throw new DuplicateCheckedExceptionWrapper(ex);
                    }
                });
            } catch (DuplicateCheckedExceptionWrapper wrapper) {
                if (wrapper.checked instanceof BadRequestException) {
                    throw (BadRequestException) wrapper.checked;
                }
                if (wrapper.checked instanceof UnauthorizedException) {
                    throw (UnauthorizedException) wrapper.checked;
                }
                throw wrapper;
            }

            if (matchedResponse != null) {
                return matchedResponse;
            }
        }

        Board board = null;
        if (request.getBoardId() != null) {
            board = boardRepository.findById(request.getBoardId())
                    .filter(b -> !b.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Board not found with id: " + request.getBoardId()));
        }

        Stream stream = null;
        if (request.getStreamId() != null) {
            stream = streamRepository.findById(request.getStreamId())
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Stream not found with id: " + request.getStreamId()));
        }

        Grade grade = null;
        if (request.getGradeId() != null) {
            grade = gradeRepository.findById(request.getGradeId())
                    .filter(g -> !g.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Grade not found with id: " + request.getGradeId()));
        }

        validatePreferredStudyPlace(request.getPreferredStudyState(), request.getPreferredStudyCity());

        LeadStatus initialStatus = resolveInitialStatus(request.getStatusId());

        Lead lead = leadMapper.toEntity(request);
        lead.setLeadCode(leadCode);
        lead.setLeadSources(sources);
        lead.recordLeadSourcesInOrder(sources);
        lead.setInterestedCourses(finalInterestedCourses);
        lead.setAssignedTo(assignedTo);
        lead.setCreatedByUser(currentUser);
        lead.setPrograms(programs);
        lead.setProgram(program);
        lead.setCourse(course);
        lead.setCourseType(courseType);
        lead.setBoard(board);
        lead.setStream(stream);
        lead.setGrade(grade);
        lead.setDepartment(department);
        lead.setCurrentStatus(initialStatus);
        lead.setPreferredStudyState(
                request.getPreferredStudyState() != null && !request.getPreferredStudyState().isBlank()
                        ? request.getPreferredStudyState().trim()
                        : null);
        lead.setPreferredStudyCity(request.getPreferredStudyCity() != null && !request.getPreferredStudyCity().isBlank()
                ? request.getPreferredStudyCity().trim()
                : null);
        validateAndApplyVisitPlanning(lead, request.getPlanningToVisitUniversity(), request.getVisitDate(),
                request.getVisitTime(), request.getVisitRemarks());
        lead.setActive(true);

        Lead saved = leadRepository.save(lead);
        log.info("Created lead: {} ({})", saved.getFullName(), saved.getLeadCode());

        LeadStatusHistory initialHistory = LeadStatusHistory.builder()
                .lead(saved)
                .previousStatus(null)
                .newStatus(initialStatus)
                .changedByUser(currentUser)
                .feedback("Lead registered in system.")
                .build();
        LeadStatusHistory savedHistory = leadStatusHistoryRepository.save(initialHistory);
        if (saved.getStatusHistories() != null) {
            saved.getStatusHistories().add(savedHistory);
        }

        // Publish allocation event for notification if pre-assigned upon creation,
        // otherwise evaluate dynamic lead auto-allocation rules engine.
        if (saved.getAssignedTo() != null && eventPublisher != null) {
            String deptName = saved.getDepartment() != null ? saved.getDepartment().getName() : "General Department";
            eventPublisher.publishEvent(com.app.datadistribution.event.LeadAllocatedEvent.builder()
                    .targetUserId(saved.getAssignedTo().getId())
                    .allocatedByUserId(currentUser != null ? currentUser.getId() : null)
                    .allocatedCount(1)
                    .departmentName(deptName)
                    .allocationTime(LocalDateTime.now())
                    .batchId(UUID.randomUUID().toString())
                    .build());
        } else if (saved.getAssignedTo() == null && leadAllocationRuleEngineService != null) {
            leadAllocationRuleEngineService.evaluateAndAllocate(saved, currentUser, "MANUAL");
        }

        LeadResponse responseDto = leadMapper.toDto(saved);
        if (responseDto != null) {
            responseDto.setMultiSource(saved.isMultiSource());
            responseDto.setIsExistingLeadMatched(false);
            responseDto.setCreationOutcome("CREATED");
        }
        return responseDto;
    }

    @Override
    @Transactional
    public LeadResponse createLeadFromExternal(LeadRequest request, User systemUser) throws BadRequestException {
        return createLeadFromExternal(request, systemUser, "Lead imported from Meta Lead Ads.");
    }

    @Override
    @Transactional
    public LeadResponse createLeadFromExternal(LeadRequest request, User systemUser, String importSourceDescription)
            throws BadRequestException {
        Set<LeadSource> sources = resolveLeadSources(request.getLeadSourceIds());
        Set<Course> interestedCourses = resolveCourses(request.getInterestedCourseIds());

        // External inbound leads (e.g. Meta Ads, Website forms) enter unassigned pool
        User assignedTo = null;
        Department department = null;

        String leadCode = request.getLeadCode();
        if (leadCode == null || leadCode.isBlank()) {
            leadCode = "LEAD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } else if (leadRepository.existsByLeadCode(leadCode)) {
            throw new BadRequestException("Lead code already exists: " + leadCode);
        }

        UUID regCourseId = request.getRegisteredCourseId() != null ? request.getRegisteredCourseId()
                : request.getCourseId();

        // Canonical Lead Academic Resolution (Course <-> Program <-> Course Type)
        com.app.datadistribution.service.dto.LeadAcademicResolutionResult academicResult = leadAcademicResolver
                .resolveLeadAcademicMappings(
                        request.getProgramIds(), regCourseId, request.getInterestedCourseIds(),
                        request.getCourseTypeId());
        Set<Program> programs = academicResult.getPrograms();
        Program program = academicResult.getProgram();
        Course course = academicResult.getCourse();
        CourseType courseType = academicResult.getCourseType();
        Set<Course> finalInterestedCourses = academicResult.getInterestedCourses();
        if (interestedCourses != null) {
            finalInterestedCourses.addAll(interestedCourses);
        }

        Board board = null;
        if (request.getBoardId() != null) {
            board = boardRepository.findById(request.getBoardId())
                    .filter(b -> !b.isDeleted())
                    .orElse(null);
        }

        Stream stream = null;
        if (request.getStreamId() != null) {
            stream = streamRepository.findById(request.getStreamId())
                    .filter(s -> !s.isDeleted())
                    .orElse(null);
        }

        Grade grade = null;
        if (request.getGradeId() != null) {
            grade = gradeRepository.findById(request.getGradeId())
                    .filter(g -> !g.isDeleted())
                    .orElse(null);
        }

        validatePreferredStudyPlace(request.getPreferredStudyState(), request.getPreferredStudyCity());

        LeadStatus initialStatus = resolveInitialStatus(request.getStatusId());

        Lead lead = leadMapper.toEntity(request);
        lead.setLeadCode(leadCode);
        lead.setLeadSources(sources);
        lead.recordLeadSourcesInOrder(sources);
        lead.setInterestedCourses(finalInterestedCourses);
        lead.setAssignedTo(assignedTo);
        lead.setCreatedByUser(systemUser);
        lead.setPrograms(programs);
        lead.setProgram(program);
        lead.setCourse(course);
        lead.setCourseType(courseType);
        lead.setBoard(board);
        lead.setStream(stream);
        lead.setGrade(grade);
        lead.setDepartment(department);
        lead.setCurrentStatus(initialStatus);
        lead.setPreferredStudyState(
                request.getPreferredStudyState() != null && !request.getPreferredStudyState().isBlank()
                        ? request.getPreferredStudyState().trim()
                        : null);
        lead.setPreferredStudyCity(request.getPreferredStudyCity() != null && !request.getPreferredStudyCity().isBlank()
                ? request.getPreferredStudyCity().trim()
                : null);
        validateAndApplyVisitPlanning(lead, request.getPlanningToVisitUniversity(), request.getVisitDate(),
                request.getVisitTime(), request.getVisitRemarks());
        lead.setActive(true);

        Lead saved = leadRepository.save(lead);
        log.info("Created external lead: {} ({})", saved.getFullName(), saved.getLeadCode());

        String feedback = (importSourceDescription != null && !importSourceDescription.isBlank())
                ? importSourceDescription
                : "Lead imported from external source.";

        LeadStatusHistory initialHistory = LeadStatusHistory.builder()
                .lead(saved)
                .previousStatus(null)
                .newStatus(initialStatus)
                .changedByUser(systemUser)
                .feedback(feedback)
                .build();
        LeadStatusHistory savedHistory = leadStatusHistoryRepository.save(initialHistory);
        if (saved.getStatusHistories() != null) {
            saved.getStatusHistories().add(savedHistory);
        }

        if (saved.getAssignedTo() == null && leadAllocationRuleEngineService != null) {
            leadAllocationRuleEngineService.evaluateAndAllocate(
                    saved,
                    systemUser,
                    resolveExternalInitiatingSource(sources, importSourceDescription));
        }

        return leadMapper.toDto(saved);
    }

    private String resolveExternalInitiatingSource(Set<LeadSource> sources, String importSourceDescription) {
        if (sources != null) {
            for (LeadSource s : sources) {
                if (s != null && s.getCode() != null && !s.getCode().isBlank()) {
                    return s.getCode().trim().toUpperCase(java.util.Locale.ROOT);
                }
            }
        }
        if (importSourceDescription != null) {
            String upper = importSourceDescription.toUpperCase(java.util.Locale.ROOT);
            if (upper.contains("META")) return "META_ADS";
            if (upper.contains("GOOGLE")) return "GOOGLE_ADS";
            if (upper.contains("WEBSITE")) return "WEBSITE";
        }
        return "EXTERNAL";
    }

    @Override
    @Transactional
    public LeadResponse update(UUID id, LeadRequest request) throws BadRequestException, UnauthorizedException {
        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);
        if (leadFieldSecurityService != null) {
            leadFieldSecurityService.validateFieldUpdates(lead, request);
        }

        if (dataScope.isSelfScope() && request.getAssignedToUserId() != null
                && !request.getAssignedToUserId().equals(dataScope.getUserId())) {
            throw new BadRequestException("Counselors can only assign leads to themselves or leave unassigned.");
        }
        if (dataScope.isDepartmentScope()) {
            if (request.getDepartmentId() != null && dataScope.getDepartmentIds() != null
                    && !dataScope.getDepartmentIds().contains(request.getDepartmentId())) {
                throw new BadRequestException("HOD cannot assign lead to department outside their scope.");
            }
            if (request.getAssignedToUserId() != null && dataScope.getDepartmentUserIds() != null
                    && !dataScope.getDepartmentUserIds().contains(request.getAssignedToUserId())) {
                throw new BadRequestException("HOD can only assign leads to members of their assigned department(s).");
            }
        }

        validatePreferredStudyPlace(request.getPreferredStudyState(), request.getPreferredStudyCity());

        Set<LeadSource> sources = resolveLeadSources(request.getLeadSourceIds());

        if (request.getInterestedCourseIds() != null) {
            Set<Course> interestedCourses = resolveCourses(request.getInterestedCourseIds());
            lead.setInterestedCourses(interestedCourses);
        }

        User assignedTo = null;
        if (request.getAssignedToUserId() != null) {
            assignedTo = userRepository.findById(request.getAssignedToUserId())
                    .filter(u -> !u.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "User not found with id: " + request.getAssignedToUserId()));
        }

        Department department = null;
        if (request.getDepartmentId() != null) {
            department = departmentRepository.findById(request.getDepartmentId())
                    .filter(d -> !d.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "Department not found with id: " + request.getDepartmentId()));
        }

        if (assignedTo != null && department != null) {
            validateLeadAssignmentDepartment(assignedTo, department);
        }

        UUID regCourseId = request.getRegisteredCourseId() != null ? request.getRegisteredCourseId()
                : request.getCourseId();

        // Canonical Lead Academic Resolution for update
        Collection<UUID> updateProgIds = request.getProgramIds();
        if (updateProgIds == null && regCourseId != null && lead.getPrograms() != null) {
            updateProgIds = lead.getPrograms().stream().map(Program::getId).collect(Collectors.toSet());
        }
        UUID effectiveCourseTypeId = request.getCourseTypeId() != null
                ? request.getCourseTypeId()
                : (lead.getCourseType() != null ? lead.getCourseType().getId() : null);

        com.app.datadistribution.service.dto.LeadAcademicResolutionResult academicResult = leadAcademicResolver
                .resolveLeadAcademicMappings(
                        updateProgIds, regCourseId, request.getInterestedCourseIds(), effectiveCourseTypeId);
        Set<Program> programs = academicResult.getPrograms();
        Course course = academicResult.getCourse();
        CourseType courseType = academicResult.getCourseType();

        Board board = null;
        if (request.getBoardId() != null) {
            board = boardRepository.findById(request.getBoardId())
                    .filter(b -> !b.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Board not found with id: " + request.getBoardId()));
        }

        Stream stream = null;
        if (request.getStreamId() != null) {
            stream = streamRepository.findById(request.getStreamId())
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Stream not found with id: " + request.getStreamId()));
        }

        Grade grade = null;
        if (request.getGradeId() != null) {
            grade = gradeRepository.findById(request.getGradeId())
                    .filter(g -> !g.isDeleted())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Grade not found with id: " + request.getGradeId()));
        }

        LeadStatus oldStatus = lead.getCurrentStatus();
        LeadStatus newStatus = null;
        if (request.getStatusId() != null) {
            newStatus = leadStatusRepository.findById(request.getStatusId())
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "Lead status not found with id: " + request.getStatusId()));
            if (!newStatus.isActive()) {
                throw new BadRequestException("Cannot assign inactive lead status: " + newStatus.getName());
            }
        }

        lead.setFullName(request.getFullName());
        lead.setPhoneNumber(request.getPhoneNumber());
        lead.setAlternatePhoneNumber(request.getAlternatePhoneNumber());
        lead.setEmail(request.getEmail());
        lead.setCity(request.getCity());
        lead.setState(request.getState());
        lead.setCountry(request.getCountry());
        lead.setPreferredStudyState(
                request.getPreferredStudyState() != null && !request.getPreferredStudyState().isBlank()
                        ? request.getPreferredStudyState().trim()
                        : null);
        lead.setPreferredStudyCity(request.getPreferredStudyCity() != null && !request.getPreferredStudyCity().isBlank()
                ? request.getPreferredStudyCity().trim()
                : null);
        validateAndApplyVisitPlanning(lead, request.getPlanningToVisitUniversity(), request.getVisitDate(),
                request.getVisitTime(), request.getVisitRemarks());
        lead.updateLeadSourcesPreservingOrder(sources);
        lead.setSourceDetails(request.getSourceDetails());
        lead.setRemarks(request.getRemarks());
        lead.setAssignedTo(assignedTo);
        if (programs != null) {
            lead.setPrograms(programs);
        }
        lead.setCourse(course);
        lead.setCourseType(courseType);
        lead.setBoard(board);
        lead.setStream(stream);
        lead.setGrade(grade);
        // Synchronize Department with assigned user (Source of Truth)
        department = LeadDepartmentResolver.resolveDepartmentForUser(assignedTo,
                department != null ? department : lead.getDepartment());
        lead.setDepartment(department);
        lead.setActive(request.isActive());
        if (request.getNextFollowUpDate() != null) {
            lead.setNextFollowUpDate(request.getNextFollowUpDate());
        }

        User currentUser = null;
        try {
            currentUser = getCurrentUserEntity();
        } catch (Exception e) {
            log.warn("Could not resolve authenticated user for lead update");
        }

        Lead updated;
        if (newStatus != null && (oldStatus == null || !oldStatus.getId().equals(newStatus.getId()))) {
            String remark = request.getRemarks() != null && !request.getRemarks().isBlank()
                    ? request.getRemarks()
                    : "Lead status updated via general lead update.";

            updated = changeLeadStatusInternal(lead, newStatus, currentUser, remark);
        } else {
            updated = leadRepository.save(lead);
        }
        LeadResponse responseDto = enrichWithActionEnforcement(leadMapper.toDto(updated), updated, currentUser);
        if (leadFieldSecurityService != null) {
            return leadFieldSecurityService.sanitizeResponse(responseDto);
        }
        return responseDto;
    }

    @Override
    @Transactional(readOnly = true)
    public LeadResponse getById(UUID id) throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));
        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadReadAccess(lead, dataScope);

        LeadResponse dto = leadMapper.toDto(lead);
        String latestRemark = resolveLatestStatusRemarkForLead(lead);
        if (latestRemark != null && !latestRemark.isBlank()) {
            dto.setLatestStatusRemark(latestRemark);
            dto.setRemarks(latestRemark);
        } else if (lead.getRemarks() != null && !lead.getRemarks().isBlank()) {
            dto.setLatestStatusRemark(lead.getRemarks());
        }
        if (lead.getAssignedTo() != null) {
            leadAvailedRepository
                    .findByLeadIdAndAvailedByUserIdAndIsDeletedFalse(lead.getId(), lead.getAssignedTo().getId())
                    .ifPresent(la -> {
                        UserMapper userMapper = org.mapstruct.factory.Mappers.getMapper(UserMapper.class);
                        dto.setAvailed(true);
                        dto.setAvailedAt(la.getAvailedAt());
                        dto.setAvailedBy(userMapper.toSummaryDto(la.getAvailedByUser()));
                    });
        }
        try {
            User currentUser = getCurrentUserEntity();
            enrichWithActionEnforcement(dto, lead, currentUser);
        } catch (Exception ignored) {
        }
        if (leadFieldSecurityService != null) {
            return leadFieldSecurityService.sanitizeResponse(dto);
        }
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPageResponse getAllLeads(PageRequestDTO pageRequest, List<UUID> leadSourceIds, UUID courseId,
            List<UUID> interestedCourseIds, UUID registeredCourseId, UUID courseTypeId, Boolean withoutCourse,
            UUID statusId, List<UUID> statusIds, UUID boardId, List<UUID> boardIds, UUID gradeId, List<UUID> gradeIds)
            throws UnauthorizedException, BadRequestException {
        return getAllLeads(pageRequest, leadSourceIds, courseId, interestedCourseIds, registeredCourseId, courseTypeId,
                null, withoutCourse, statusId, statusIds, boardId, boardIds, gradeId, gradeIds, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPageResponse getAllLeads(PageRequestDTO pageRequest, List<UUID> leadSourceIds, UUID courseId,
            List<UUID> interestedCourseIds, UUID registeredCourseId, UUID courseTypeId, Boolean withoutCourse,
            UUID statusId, List<UUID> statusIds, UUID boardId, List<UUID> boardIds, UUID gradeId, List<UUID> gradeIds,
            Boolean availed) throws UnauthorizedException, BadRequestException {
        return getAllLeads(pageRequest, leadSourceIds, courseId, interestedCourseIds, registeredCourseId, courseTypeId,
                null, withoutCourse, statusId, statusIds, boardId, boardIds, gradeId, gradeIds, null, null, null, null,
                availed, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPageResponse getAllLeads(PageRequestDTO pageRequest, List<UUID> leadSourceIds, UUID courseId,
            List<UUID> interestedCourseIds, UUID registeredCourseId, UUID courseTypeId, List<UUID> courseTypeIds,
            Boolean withoutCourse, UUID statusId, List<UUID> statusIds, UUID boardId, List<UUID> boardIds, UUID gradeId,
            List<UUID> gradeIds, List<UUID> departmentIds, List<UUID> assignedUserIds, Boolean allotted,
            Boolean availed, UUID availedByUserId, List<UUID> availedByUserIds, java.time.LocalDate availedFrom,
            java.time.LocalDate availedTo, java.time.LocalDate startDate, java.time.LocalDate endDate,
            java.time.LocalDate updatedFrom, java.time.LocalDate updatedTo)
            throws UnauthorizedException, BadRequestException {
        return getAllLeads(pageRequest, leadSourceIds, courseId, interestedCourseIds, registeredCourseId, courseTypeId,
                courseTypeIds, withoutCourse, statusId, statusIds, boardId, boardIds, gradeId, gradeIds, departmentIds,
                assignedUserIds, allotted, null, availed, availedByUserId, availedByUserIds, availedFrom, availedTo,
                startDate, endDate, updatedFrom, updatedTo, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public LeadPageResponse getAllLeads(
            PageRequestDTO pageRequest,
            List<UUID> leadSourceIds,
            UUID courseId,
            List<UUID> interestedCourseIds,
            UUID registeredCourseId,
            UUID courseTypeId,
            List<UUID> courseTypeIds,
            Boolean withoutCourse,
            Boolean withoutCourseType,
            Boolean withoutProgram,
            Boolean withoutGrade,
            Boolean withoutBoard,
            Boolean withoutStream,
            Boolean unmapped,
            com.app.datadistribution.enums.RegistrationStatus registrationStatus,
            UUID statusId,
            List<UUID> statusIds,
            UUID boardId,
            List<UUID> boardIds,
            UUID streamId,
            List<UUID> streamIds,
            UUID gradeId,
            List<UUID> gradeIds,
            List<UUID> departmentIds,
            List<UUID> assignedUserIds,
            Boolean allotted,
            Boolean multiSource,
            Boolean availed,
            UUID availedByUserId,
            List<UUID> availedByUserIds,
            LocalDate availedFrom,
            LocalDate availedTo,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate updatedFrom,
            LocalDate updatedTo,
            UUID leadStatusHistoryId,
            List<UUID> leadStatusHistoryIds,
            String leadStatusHistory) throws UnauthorizedException, BadRequestException {
        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();

        String sortBy = pageRequest.getSortBy();
        if (sortBy == null || !ALLOWED_LEAD_SORT_FIELDS.contains(sortBy)) {
            sortBy = "createdAt";
        }
        Sort.Direction direction = Sort.Direction.fromString(
                pageRequest.getSortDirection() != null ? pageRequest.getSortDirection() : "ASC");
        Pageable pageable = PageRequest.of(pageRequest.getPage(), pageRequest.getSize(), Sort.by(direction, sortBy));

        Specification<Lead> spec = leadDataScopeService.getLeadScopeSpecification(dataScope);

        if (leadSourceIds != null && !leadSourceIds.isEmpty()) {
            spec = andSpec(spec, filterBySources(leadSourceIds));
        }
        if (courseId != null) {
            spec = andSpec(spec, filterByCourse(courseId));
        }
        if (interestedCourseIds != null && !interestedCourseIds.isEmpty()) {
            spec = andSpec(spec, filterByInterestedCourses(interestedCourseIds));
        }
        if (registeredCourseId != null) {
            spec = andSpec(spec, filterByCourse(registeredCourseId));
        }
        if (courseTypeId != null) {
            spec = andSpec(spec, filterByCourseType(courseTypeId));
        } else if (courseTypeIds != null && !courseTypeIds.isEmpty()) {
            spec = andSpec(spec, filterByCourseTypeIds(courseTypeIds));
        }
        if (Boolean.TRUE.equals(withoutCourse)) {
            spec = andSpec(spec, filterWithoutCourse());
        }
        if (Boolean.TRUE.equals(withoutCourseType)) {
            spec = andSpec(spec, LeadFilterSpecification.filterWithoutCourseType());
        }
        if (Boolean.TRUE.equals(withoutProgram)) {
            spec = andSpec(spec, LeadFilterSpecification.filterWithoutProgram());
        }
        if (Boolean.TRUE.equals(withoutGrade)) {
            spec = andSpec(spec, LeadFilterSpecification.filterWithoutGrade());
        }
        if (Boolean.TRUE.equals(withoutBoard)) {
            spec = andSpec(spec, LeadFilterSpecification.filterWithoutBoard());
        }
        if (Boolean.TRUE.equals(withoutStream)) {
            spec = andSpec(spec, LeadFilterSpecification.filterWithoutStream());
        }
        if (Boolean.TRUE.equals(unmapped)) {
            spec = andSpec(spec, LeadFilterSpecification.filterUnmapped());
        }
        if (registrationStatus != null) {
            spec = andSpec(spec, LeadFilterSpecification.filterByRegistrationStatus(registrationStatus));
        }
        if (statusId != null) {
            spec = andSpec(spec, filterByStatus(statusId));
        } else if (statusIds != null && !statusIds.isEmpty()) {
            spec = andSpec(spec, filterByStatusIds(statusIds));
        }
        if (boardId != null) {
            spec = andSpec(spec, filterByBoard(boardId));
        } else if (boardIds != null && !boardIds.isEmpty()) {
            spec = andSpec(spec, filterByBoardIds(boardIds));
        }
        if (streamId != null) {
            spec = andSpec(spec, LeadFilterSpecification.filterByStream(streamId));
        } else if (streamIds != null && !streamIds.isEmpty()) {
            spec = andSpec(spec, LeadFilterSpecification.filterByStreamIds(streamIds));
        }
        if (gradeId != null) {
            spec = andSpec(spec, filterByGrade(gradeId));
        } else if (gradeIds != null && !gradeIds.isEmpty()) {
            spec = andSpec(spec, filterByGradeIds(gradeIds));
        }
        if (departmentIds != null && !departmentIds.isEmpty()) {
            spec = andSpec(spec, filterByDepartmentIds(departmentIds));
        }
        if (assignedUserIds != null && !assignedUserIds.isEmpty()) {
            spec = andSpec(spec, filterByAssignedUserIds(assignedUserIds));
        }
        if (allotted != null) {
            spec = andSpec(spec, filterByAllotted(allotted));
        }
        if (multiSource != null) {
            spec = andSpec(spec, filterByMultiSource(multiSource));
        }
        if (availed != null || availedByUserId != null || (availedByUserIds != null && !availedByUserIds.isEmpty())
                || availedFrom != null || availedTo != null) {
            spec = andSpec(spec,
                    filterByAvailedDetails(availed, availedByUserId, availedByUserIds, availedFrom, availedTo));
        }
        if (startDate != null || endDate != null) {
            spec = andSpec(spec, filterByCreatedDateRange(startDate, endDate));
        }
        if (updatedFrom != null || updatedTo != null) {
            spec = andSpec(spec, filterByUpdatedDateRange(updatedFrom, updatedTo));
        }
        if (pageRequest.getSearch() != null && !pageRequest.getSearch().isBlank()) {
            spec = andSpec(spec, searchLeads(pageRequest.getSearch()));
        }
        List<UUID> resolvedHistoryStatusIds = resolveStatusHistoryIds(leadStatusHistoryId, leadStatusHistoryIds,
                leadStatusHistory);
        if (!resolvedHistoryStatusIds.isEmpty()) {
            spec = andSpec(spec, filterByStatusHistory(resolvedHistoryStatusIds));
        } else if (leadStatusHistory != null && !leadStatusHistory.trim().isEmpty()) {
            // User provided a history filter string that resolved to 0 valid statuses ->
            // match nothing
            spec = andSpec(spec, (root, query, cb) -> cb.disjunction());
        }

        Page<Lead> page = leadRepository.findAll(spec, pageable);
        List<Lead> leads = page.getContent();

        // Batch resolve availed records for loaded leads to avoid N+1 queries
        List<UUID> leadIds = leads.stream().map(Lead::getId).collect(Collectors.toList());
        Map<UUID, Map<UUID, LeadAvailed>> availedByLeadAndUser = new HashMap<>();
        if (!leadIds.isEmpty()) {
            List<LeadAvailed> availedList = leadAvailedRepository.findByLeadIdInAndIsDeletedFalse(leadIds);
            for (LeadAvailed la : availedList) {
                if (la.getLead() != null && la.getAvailedByUser() != null) {
                    availedByLeadAndUser
                            .computeIfAbsent(la.getLead().getId(), k -> new HashMap<>())
                            .put(la.getAvailedByUser().getId(), la);
                }
            }
        }

        Map<UUID, String> latestStatusRemarksByLeadId = resolveLatestStatusRemarks(leadIds, leads);

        UserMapper userMapper = org.mapstruct.factory.Mappers.getMapper(UserMapper.class);
        List<LeadResponse> content = leads.stream()
                .map(lead -> {
                    LeadResponse leadDto = leadMapper.toDto(lead);
                    String latestRemark = latestStatusRemarksByLeadId.get(lead.getId());
                    if (latestRemark != null && !latestRemark.isBlank()) {
                        leadDto.setLatestStatusRemark(latestRemark);
                        leadDto.setRemarks(latestRemark);
                    } else if (lead.getRemarks() != null && !lead.getRemarks().isBlank()) {
                        leadDto.setLatestStatusRemark(lead.getRemarks());
                    }
                    if (lead.getAssignedTo() != null) {
                        Map<UUID, LeadAvailed> userMap = availedByLeadAndUser.get(lead.getId());
                        if (userMap != null && userMap.containsKey(lead.getAssignedTo().getId())) {
                            LeadAvailed la = userMap.get(lead.getAssignedTo().getId());
                            leadDto.setAvailed(true);
                            leadDto.setAvailedAt(la.getAvailedAt());
                            leadDto.setAvailedBy(userMapper.toSummaryDto(la.getAvailedByUser()));
                        }
                    }
                    return leadDto;
                })
                .collect(Collectors.toList());

        if (leadFieldSecurityService != null) {
            leadFieldSecurityService.sanitizeResponses(content);
        }

        return LeadPageResponse.builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Override
    @Transactional
    public LeadResponse addInterestedCourses(UUID leadId, List<UUID> courseIds)
            throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        Set<Course> coursesToAdd = resolveCourses(courseIds);
        if (lead.getInterestedCourses() == null) {
            lead.setInterestedCourses(new HashSet<>());
        }
        lead.getInterestedCourses().addAll(coursesToAdd);

        Lead updated = leadRepository.save(lead);
        log.info("Added {} interested courses to lead {}", coursesToAdd.size(), lead.getLeadCode());
        return leadMapper.toDto(updated);
    }

    @Override
    @Transactional
    public LeadResponse removeInterestedCourse(UUID leadId, UUID courseId)
            throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        if (lead.getInterestedCourses() != null) {
            lead.getInterestedCourses().removeIf(c -> c.getId().equals(courseId));
        }

        Lead updated = leadRepository.save(lead);
        log.info("Removed interested course {} from lead {}", courseId, lead.getLeadCode());
        return leadMapper.toDto(updated);
    }

    @Override
    @Transactional
    public LeadResponse updateLeadCourses(UUID leadId,
            com.app.datadistribution.dto.lead.LeadCoursesUpdateRequest request)
            throws UnauthorizedException, BadRequestException {
        if (leadId == null) {
            throw new BadRequestException("Lead ID is required");
        }
        if (request == null || request.getCourseIds() == null) {
            throw new BadRequestException("Course IDs list is required");
        }

        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        Set<Course> resolvedCourses = new HashSet<>();
        for (UUID courseId : request.getCourseIds()) {
            if (courseId == null) {
                throw new BadRequestException("Course ID cannot be null");
            }
            Course course = courseRepository.findById(courseId)
                    .filter(c -> !c.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException("Course not found with id: " + courseId));
            if (!course.isActive()) {
                throw new BadRequestException("Cannot select inactive course: " + course.getCourseName());
            }
            resolvedCourses.add(course);
        }

        lead.setInterestedCourses(resolvedCourses);
        Lead updated = leadRepository.save(lead);
        log.info("Updated courses for lead {}: {} courses assigned", lead.getLeadCode(), resolvedCourses.size());
        return leadMapper.toDto(updated);
    }

    @Override
    @Transactional
    public LeadResponse registerCourse(UUID leadId, UUID courseId) throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        Course course = courseRepository.findById(courseId)
                .filter(c -> !c.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Course not found with id: " + courseId));

        lead.setCourse(course);
        if (lead.getInterestedCourses() == null) {
            lead.setInterestedCourses(new HashSet<>());
        }
        lead.getInterestedCourses().add(course);

        Lead updated = leadRepository.save(lead);
        log.info("Registered lead {} in course {}", lead.getLeadCode(), course.getCourseName());
        return leadMapper.toDto(updated);
    }

    @Override
    @Transactional
    public void deleteLead(UUID id) throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        lead.setDeleted(true);
        leadRepository.save(lead);
        log.info("Soft deleted lead: {}", lead.getLeadCode());
    }

    /**
     * Centralized status change method to be used by all status modification
     * workflows.
     * Ensures:
     * 1. Old status is captured before mutation.
     * 2. New status is validated (not null, not deleted, active).
     * 3. No duplicate history is created if status didn't actually change.
     * 4. A new immutable LeadStatusHistory record is created with previousStatus
     * and newStatus.
     * 5. The bidirectional relationship with Lead.statusHistories is synchronized.
     * 6. Both Lead and LeadStatusHistory are persisted within the same transaction.
     */
    @Transactional
    public Lead changeLeadStatusInternal(Lead lead, LeadStatus newStatus, User currentUser, String feedbackOrRemarks)
            throws BadRequestException {
        return leadStatusTransitionService.executeStatusTransition(lead, newStatus, currentUser, feedbackOrRemarks);
    }

    private boolean isRegisteredStatus(LeadStatus status) {
        if (status == null)
            return false;
        String code = status.getCode() != null ? status.getCode().trim().toUpperCase() : "";
        String name = status.getName() != null ? status.getName().trim().toUpperCase() : "";
        if ("REGISTERED".equals(code) || "REGISTERED".equals(name)) {
            return true;
        }
        if (leadStatusTransitionService != null) {
            try {
                return leadStatusTransitionService.isRegisteredStatus(status);
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    @Override
    @Transactional
    public LeadResponse changeStatus(UUID id, LeadStatusChangeRequest request)
            throws BadRequestException, UnauthorizedException {
        log.info("[changeStatus] Received request for lead ID: {}, request: {}", id, request);
        try {
            Lead lead = leadRepository.findById(id)
                    .filter(l -> !l.isDeleted())
                    .orElseThrow(() -> {
                        log.warn("[changeStatus] Lead not found or deleted with ID: {}", id);
                        return new ResourcesNotFoundException("Lead not found with id: " + id);
                    });

            log.info("[changeStatus] Found lead: {} ({}), currentStatus: {}",
                    lead.getFullName(), lead.getLeadCode(),
                    lead.getCurrentStatus() != null
                            ? lead.getCurrentStatus().getName() + " [ID: " + lead.getCurrentStatus().getId() + "]"
                            : "null");

            UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
            log.info("[changeStatus] Validating lead write access for user scope: {}", dataScope);
            leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

            LeadStatus newStatus = resolveNewStatus(request);
            log.info("[changeStatus] Resolved target status: {} [ID: {}, Code: {}]",
                    newStatus.getName(), newStatus.getId(), newStatus.getCode());

            User currentUser = getCurrentUserEntity();
            log.info("[changeStatus] Executing user: {} [ID: {}]",
                    currentUser != null ? currentUser.getUsername() : "null",
                    currentUser != null ? currentUser.getId() : "null");

            LeadStatus oldStatus = lead.getCurrentStatus();
            boolean statusChanged = (oldStatus == null || !oldStatus.getId().equals(newStatus.getId()));
            log.info("[changeStatus] Status transition check: oldStatus={}, newStatus={}, statusChanged={}",
                    oldStatus != null ? oldStatus.getName() + " (" + oldStatus.getId() + ")" : "null",
                    newStatus != null ? newStatus.getName() + " (" + newStatus.getId() + ")" : "null",
                    statusChanged);

            // Defensive: If lead is already REGISTERED, reject any calling or other
            // non-registered status changes
            if (isRegisteredStatus(oldStatus)) {
                if (isRegisteredStatus(newStatus)) {
                    log.info(
                            "[changeStatus] Lead {} is already REGISTERED and new status is also REGISTERED. Idempotent return.",
                            lead.getLeadCode());
                    return enrichWithActionEnforcement(leadMapper.toDto(lead), lead, currentUser);
                }
                throw new BadRequestException(
                        "Lead is already registered. Calling workflow is terminated and status cannot be changed to "
                                + newStatus.getName() + ".");
            }

            String effectiveFeedback = (request.getFeedback() != null && !request.getFeedback().isBlank())
                    ? request.getFeedback().trim()
                    : "Lead status changed to " + newStatus.getName();

            // CRITICAL BUSINESS GATE: If requested status is REGISTERED, execute CMS
            // student verification first
            if (isRegisteredStatus(newStatus)) {
                if (!statusChanged && lead
                        .getRegistrationStatus() == com.app.datadistribution.enums.RegistrationStatus.COMPLETED_MATCHED) {
                    log.info("[changeStatus] Lead {} is already REGISTERED and verified. Idempotent return.",
                            lead.getLeadCode());
                    return enrichWithActionEnforcement(leadMapper.toDto(lead), lead, currentUser);
                }

                com.app.datadistribution.integration.cms.dto.StudentVerificationRequest verificationReq = com.app.datadistribution.integration.cms.dto.StudentVerificationRequest
                        .builder()
                        .leadId(lead.getId())
                        .studentName(lead.getFullName())
                        .mobile(lead.getPhoneNumber())
                        .alternateMobile(lead.getAlternatePhoneNumber())
                        .email(lead.getEmail())
                        .city(lead.getCity())
                        .state(lead.getState())
                        .courseName(lead.getCourse() != null ? lead.getCourse().getCourseName()
                                : (lead.getInterestedCourses() != null && !lead.getInterestedCourses().isEmpty()
                                        ? lead.getInterestedCourses().iterator().next().getCourseName()
                                        : null))
                        .enrollmentId(lead.getEnrollmentId())
                        .build();

                if (!verificationReq.hasIdentifyingFields()) {
                    lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.CHECK_REJECTED);
                    lead.setRegistrationCheckFailureReason(
                            "Insufficient identifying student data provided (mobile, email, or student name required for CMS check).");
                    lead.setRegistrationCheckedAt(LocalDateTime.now());
                    leadRepository.save(lead);
                    throw new BadRequestException(
                            "Student registration check failed: Insufficient identifying information. Registration is pending admin review.");
                }

                log.info("[changeStatus] Triggering CMS verification for lead {} before REGISTERED transition",
                        lead.getLeadCode());
                com.app.datadistribution.integration.cms.dto.StudentVerificationResponse verificationResp = studentVerificationService
                        .verifyStudent(verificationReq);

                boolean isMatchSuccess = verificationResp.isVerified() && (verificationResp
                        .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.MATCH_CONFIRMED
                        || verificationResp
                                .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.FULL_MATCH
                        || verificationResp
                                .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.HIGH_CONFIDENCE_MATCH);

                if (isMatchSuccess) {
                    log.info("[changeStatus] CMS verification SUCCESS for lead {}. Match score: {}", lead.getLeadCode(),
                            verificationResp.getConfidenceScore());
                    // Sync student data from CMS if available
                    if (verificationResp.getMatchedStudents() != null
                            && !verificationResp.getMatchedStudents().isEmpty()) {
                        com.app.datadistribution.integration.cms.dto.MatchedStudentDTO primaryMatch = verificationResp
                                .getMatchedStudents().get(0);
                        if (primaryMatch.getEnrollmentNumber() != null
                                && !primaryMatch.getEnrollmentNumber().isBlank()) {
                            lead.setEnrollmentId(primaryMatch.getEnrollmentNumber().trim());
                        }
                        if (primaryMatch.getStudentName() != null && !primaryMatch.getStudentName().isBlank()) {
                            lead.setFullName(primaryMatch.getStudentName().trim());
                        }
                        if ((lead.getEmail() == null || lead.getEmail().isBlank()) && primaryMatch.getEmail() != null
                                && !primaryMatch.getEmail().isBlank()) {
                            lead.setEmail(primaryMatch.getEmail().trim());
                        }
                    }
                    lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.COMPLETED_MATCHED);
                    lead.setCmsMatchScore(verificationResp.getConfidenceScore());
                    lead.setRegistrationCheckedAt(LocalDateTime.now());
                    lead.setRegistrationCheckFailureReason(null);
                } else if (verificationResp
                        .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.ERROR) {
                    log.warn("[changeStatus] CMS verification encountered service error for lead {}: {}",
                            lead.getLeadCode(), verificationResp.getMessage());
                    lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.CHECK_PENDING);
                    lead.setRegistrationCheckFailureReason(
                            verificationResp.getMessage() != null ? verificationResp.getMessage()
                                    : "CMS service temporarily unavailable.");
                    lead.setRegistrationCheckedAt(LocalDateTime.now());
                    leadRepository.save(lead);
                    throw new BadRequestException(
                            "CMS verification service temporarily unavailable. Registration marked as check pending for admin review.");
                } else {
                    log.warn(
                            "[changeStatus] CMS verification NOT FULL_MATCH for lead {}. Match status: {}, Message: {}",
                            lead.getLeadCode(), verificationResp.getMatchStatus(), verificationResp.getMessage());
                    lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.CHECK_REJECTED);
                    String reason = verificationResp.getMessage() != null && !verificationResp.getMessage().isBlank()
                            ? verificationResp.getMessage()
                            : "Student not matched in CMS (" + (verificationResp.getMatchStatus() != null
                                    ? verificationResp.getMatchStatus().name()
                                    : "NO_MATCH") + ")";
                    lead.setRegistrationCheckFailureReason(reason);
                    lead.setCmsMatchScore(verificationResp.getConfidenceScore());
                    lead.setRegistrationCheckedAt(LocalDateTime.now());
                    leadRepository.save(lead);
                    throw new BadRequestException(
                            "Student registration check failed: " + reason + ". Registration is pending admin review.");
                }
            }

            Lead updated;
            if (statusChanged) {
                log.info("[changeStatus] Invoking changeLeadStatusInternal for lead {}", lead.getLeadCode());
                updated = changeLeadStatusInternal(lead, newStatus, currentUser, effectiveFeedback);
                log.info(
                        "[changeStatus] changeLeadStatusInternal completed successfully. New lead currentStatus is: {}",
                        (updated != null && updated.getCurrentStatus() != null) ? updated.getCurrentStatus().getName()
                                : "null");
            } else {
                log.info("[changeStatus] Status is unchanged. Skipping status transition for lead {}",
                        lead.getLeadCode());
                updated = leadRepository.save(lead);
            }

            LeadFeedback feedback = LeadFeedback.builder()
                    .lead(updated)
                    .createdByUser(currentUser)
                    .feedback(effectiveFeedback)
                    .statusAtTime(newStatus)
                    .build();
            LeadFeedback savedFeedback = leadFeedbackRepository.save(feedback);
            log.info("[changeStatus] Saved LeadFeedback [ID: {}] for lead {}",
                    savedFeedback != null ? savedFeedback.getId() : "persisted", lead.getLeadCode());

            LeadResponse response = enrichWithActionEnforcement(leadMapper.toDto(updated), updated, currentUser);
            log.info("[changeStatus] Successfully completed status change for lead {}. Returned DTO status: {}",
                    lead.getLeadCode(),
                    (response != null && response.getCurrentStatus() != null) ? response.getCurrentStatus().getName()
                            : "null");
            return response;
        } catch (Exception e) {
            log.error("[changeStatus] ERROR changing status for lead ID: {}. Request: {}. Reason: {}",
                    id, request, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional
    public LeadResponse manualApproveRegistration(UUID id,
            com.app.datadistribution.dto.lead.ManualRegistrationApprovalRequest request)
            throws UnauthorizedException, BadRequestException {
        User currentUser = getCurrentUserEntity();
        if (currentUser.getRoles() == null || currentUser.getRoles().stream()
                .noneMatch(r -> RoleType.SUPER_ADMIN.name().equalsIgnoreCase(r.getName())
                        || RoleType.ADMIN.name().equalsIgnoreCase(r.getName()))) {
            throw new UnauthorizedException("Only Admin or Super Admin can manually approve lead registration.");
        }

        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        if (request.getRegisteredCourseId() != null) {
            Course course = courseRepository.findById(request.getRegisteredCourseId())
                    .filter(c -> !c.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "Course not found with id: " + request.getRegisteredCourseId()));
            if (!course.isActive()) {
                throw new BadRequestException("Cannot assign inactive course: " + course.getCourseName());
            }
            lead.setCourse(course);
            if (lead.getInterestedCourses() == null) {
                lead.setInterestedCourses(new HashSet<>());
            }
            lead.getInterestedCourses().add(course);
        } else if (lead.getCourse() == null) {
            throw new BadRequestException("Registered course is required to approve registration.");
        }

        if (request.getEnrollmentId() != null && !request.getEnrollmentId().isBlank()) {
            lead.setEnrollmentId(request.getEnrollmentId().trim());
        }

        lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.MANUALLY_APPROVED);
        lead.setRegistrationApprovedAt(LocalDateTime.now());
        lead.setRegistrationApprovedByUser(currentUser);
        lead.setRegistrationCheckFailureReason(null);

        LeadStatus registeredStatus = leadStatusRepository.findByCodeIgnoreCase("REGISTERED")
                .filter(s -> !s.isDeleted() && s.isActive())
                .or(() -> leadStatusRepository.findByNameIgnoreCase("Registered")
                        .filter(s -> !s.isDeleted() && s.isActive()))
                .orElseThrow(() -> new ResourcesNotFoundException("REGISTERED lead status not configured in database"));

        String feedback = request.getRemarks() != null && !request.getRemarks().isBlank()
                ? request.getRemarks().trim()
                : "Registration manually approved by " + currentUser.getUsername();

        Lead updated = changeLeadStatusInternal(lead, registeredStatus, currentUser, feedback);

        LeadFeedback fb = LeadFeedback.builder()
                .lead(updated)
                .createdByUser(currentUser)
                .feedback(feedback)
                .statusAtTime(registeredStatus)
                .build();
        leadFeedbackRepository.save(fb);

        log.info("Lead {} registration manually approved by user {}", lead.getLeadCode(), currentUser.getUsername());
        return enrichWithActionEnforcement(leadMapper.toDto(updated), updated, currentUser);
    }

    @Override
    @Transactional
    public LeadResponse retryCmsVerification(UUID id) throws UnauthorizedException, BadRequestException {
        User currentUser = getCurrentUserEntity();
        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        com.app.datadistribution.integration.cms.dto.StudentVerificationRequest verificationReq = com.app.datadistribution.integration.cms.dto.StudentVerificationRequest
                .builder()
                .leadId(lead.getId())
                .studentName(lead.getFullName())
                .mobile(lead.getPhoneNumber())
                .alternateMobile(lead.getAlternatePhoneNumber())
                .email(lead.getEmail())
                .city(lead.getCity())
                .state(lead.getState())
                .courseName(lead.getCourse() != null ? lead.getCourse().getCourseName()
                        : (lead.getInterestedCourses() != null && !lead.getInterestedCourses().isEmpty()
                                ? lead.getInterestedCourses().iterator().next().getCourseName()
                                : null))
                .enrollmentId(lead.getEnrollmentId())
                .build();

        if (!verificationReq.hasIdentifyingFields()) {
            lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.CHECK_REJECTED);
            lead.setRegistrationCheckFailureReason(
                    "Insufficient identifying information (phone, email, or student name required for CMS check).");
            lead.setRegistrationCheckedAt(LocalDateTime.now());
            leadRepository.save(lead);
            throw new BadRequestException("Student verification failed: Insufficient student identifying information.");
        }

        com.app.datadistribution.integration.cms.dto.StudentVerificationResponse verificationResp = studentVerificationService
                .verifyStudent(verificationReq);

        boolean isMatchSuccess = verificationResp.isVerified() && (verificationResp
                .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.MATCH_CONFIRMED
                || verificationResp
                        .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.FULL_MATCH
                || verificationResp
                        .getMatchStatus() == com.app.datadistribution.integration.cms.enums.MatchStatus.HIGH_CONFIDENCE_MATCH);

        if (isMatchSuccess) {
            if (verificationResp.getMatchedStudents() != null && !verificationResp.getMatchedStudents().isEmpty()) {
                com.app.datadistribution.integration.cms.dto.MatchedStudentDTO primaryMatch = verificationResp
                        .getMatchedStudents().get(0);
                if (primaryMatch.getEnrollmentNumber() != null && !primaryMatch.getEnrollmentNumber().isBlank()) {
                    lead.setEnrollmentId(primaryMatch.getEnrollmentNumber().trim());
                }
                if (primaryMatch.getStudentName() != null && !primaryMatch.getStudentName().isBlank()) {
                    lead.setFullName(primaryMatch.getStudentName().trim());
                }
                if ((lead.getEmail() == null || lead.getEmail().isBlank()) && primaryMatch.getEmail() != null
                        && !primaryMatch.getEmail().isBlank()) {
                    lead.setEmail(primaryMatch.getEmail().trim());
                }
            }
            lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.COMPLETED_MATCHED);
            lead.setCmsMatchScore(verificationResp.getConfidenceScore());
            lead.setRegistrationCheckedAt(LocalDateTime.now());
            lead.setRegistrationCheckFailureReason(null);

            LeadStatus registeredStatus = leadStatusRepository.findByCodeIgnoreCase("REGISTERED")
                    .filter(s -> !s.isDeleted() && s.isActive())
                    .or(() -> leadStatusRepository.findByNameIgnoreCase("Registered")
                            .filter(s -> !s.isDeleted() && s.isActive()))
                    .orElseThrow(() -> new ResourcesNotFoundException("REGISTERED status not found"));

            Lead updated = changeLeadStatusInternal(lead, registeredStatus, currentUser,
                    "Student verified with CMS on retry.");
            return enrichWithActionEnforcement(leadMapper.toDto(updated), updated, currentUser);
        } else {
            lead.setRegistrationStatus(com.app.datadistribution.enums.RegistrationStatus.CHECK_REJECTED);
            String reason = verificationResp.getMessage() != null && !verificationResp.getMessage().isBlank()
                    ? verificationResp.getMessage()
                    : "Student not matched in CMS ("
                            + (verificationResp.getMatchStatus() != null ? verificationResp.getMatchStatus().name()
                                    : "NO_MATCH")
                            + ")";
            lead.setRegistrationCheckFailureReason(reason);
            lead.setCmsMatchScore(verificationResp.getConfidenceScore());
            lead.setRegistrationCheckedAt(LocalDateTime.now());
            leadRepository.save(lead);
            throw new BadRequestException("Student verification failed: " + reason);
        }
    }

    @Override
    @Transactional
    public LeadAvailedResponse markLeadAsAvailed(UUID leadId) throws UnauthorizedException, BadRequestException {
        User currentUser = getCurrentUserEntity();

        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        if (lead.getAssignedTo() == null) {
            throw new BadRequestException("Lead must be assigned before it can be marked as availed.");
        }

        if (!lead.getAssignedTo().getId().equals(currentUser.getId())) {
            throw new UnauthorizedException("Only the currently assigned user can mark this lead as availed.");
        }

        // Check if already availed for this lead and current assigned user
        Optional<LeadAvailed> existing = leadAvailedRepository
                .findByLeadIdAndAvailedByUserIdAndIsDeletedFalse(lead.getId(), currentUser.getId());
        if (existing.isPresent()) {
            log.info("Lead {} is already marked as availed by user {}", lead.getLeadCode(), currentUser.getUsername());
            return leadMapper.toDto(existing.get());
        }

        // Find latest assignment history for this lead if available
        LeadAssignmentHistory currentAssignment = null;
        List<LeadAssignmentHistory> histories = leadAssignmentHistoryRepository
                .findByLeadIdOrderByCreatedAtDesc(lead.getId());
        if (histories != null && !histories.isEmpty()) {
            currentAssignment = histories.get(0);
        }

        LeadAvailed leadAvailed = LeadAvailed.builder()
                .lead(lead)
                .availedByUser(currentUser)
                .assignmentHistory(currentAssignment)
                .availedAt(LocalDateTime.now())
                .build();

        LeadAvailed saved = leadAvailedRepository.save(leadAvailed);

        if (lead.getAvailedRecords() != null) {
            lead.getAvailedRecords().add(saved);
        }

        log.info("Lead {} marked as availed by assigned user {} at {}",
                lead.getLeadCode(), currentUser.getUsername(), saved.getAvailedAt());

        return leadMapper.toDto(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadStatusHistoryResponse> getStatusHistoryByLeadId(UUID leadId)
            throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadReadAccess(lead, dataScope);

        List<LeadStatusHistory> histories = leadStatusHistoryRepository
                .findByLeadIdOrderByCreatedAtDescIdDesc(lead.getId());
        return histories.stream()
                .map(leadMapper::toDto)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public LeadStatusHistoryPageResponse getStatusHistoryByLeadId(UUID leadId, PageRequestDTO pageRequest)
            throws UnauthorizedException, BadRequestException {
        Lead lead = leadRepository.findById(leadId)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadReadAccess(lead, dataScope);

        String sortBy = pageRequest.getSortBy();
        if (sortBy == null || sortBy.isBlank() || "changedAt".equalsIgnoreCase(sortBy)) {
            sortBy = "createdAt";
        }
        Sort.Direction direction = Sort.Direction.fromString(
                pageRequest.getSortDirection() != null ? pageRequest.getSortDirection() : "DESC");
        Pageable pageable = PageRequest.of(pageRequest.getPage(), pageRequest.getSize(), Sort.by(direction, sortBy));

        Page<LeadStatusHistory> page = leadStatusHistoryRepository.findByLeadId(lead.getId(), pageable);
        List<LeadStatusHistoryResponse> content = page.getContent().stream()
                .map(leadMapper::toDto)
                .collect(Collectors.toList());

        return LeadStatusHistoryPageResponse.builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<LeadSourceStatsResponse> getSourceWiseStats() throws UnauthorizedException, BadRequestException {
        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Lead> root = query.from(Lead.class);
        jakarta.persistence.criteria.SetJoin<Lead, LeadSource> sourceJoin = root.joinSet("leadSources",
                jakarta.persistence.criteria.JoinType.INNER);

        List<Predicate> predicates = new ArrayList<>();
        predicates.add(leadDataScopeService.buildScopePredicate(cb, root, dataScope));
        predicates.add(cb.equal(sourceJoin.get("isDeleted"), false));

        query.select(cb.tuple(sourceJoin.get("id").alias("id"), sourceJoin.get("name").alias("name"),
                cb.countDistinct(root.get("id")).alias("count")));
        query.where(predicates.toArray(new Predicate[0]));
        query.groupBy(sourceJoin.get("id"), sourceJoin.get("name"));

        List<Tuple> tuples = entityManager.createQuery(query).getResultList();
        List<LeadSourceStatsResponse> stats = new ArrayList<>();
        for (Tuple t : tuples) {
            UUID sourceId = t.get("id", UUID.class);
            String sourceName = t.get("name", String.class);
            Long count = t.get("count", Long.class);
            stats.add(LeadSourceStatsResponse.builder()
                    .sourceId(sourceId)
                    .sourceName(sourceName)
                    .count(count)
                    .build());
        }
        return stats;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Long> getStatusWiseStats() throws UnauthorizedException, BadRequestException {
        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tuple> query = cb.createTupleQuery();
        Root<Lead> root = query.from(Lead.class);
        jakarta.persistence.criteria.Join<Lead, LeadStatus> statusJoin = root.join("currentStatus",
                jakarta.persistence.criteria.JoinType.INNER);

        List<Predicate> predicates = new ArrayList<>();
        predicates.add(leadDataScopeService.buildScopePredicate(cb, root, dataScope));
        predicates.add(cb.equal(statusJoin.get("isDeleted"), false));

        query.select(cb.tuple(statusJoin.get("code").alias("code"), cb.countDistinct(root.get("id")).alias("count")));
        query.where(predicates.toArray(new Predicate[0]));
        query.groupBy(statusJoin.get("code"));

        List<Tuple> tuples = entityManager.createQuery(query).getResultList();
        Map<String, Long> stats = new HashMap<>();
        for (Tuple t : tuples) {
            String code = t.get("code", String.class);
            Long count = t.get("count", Long.class);
            if (code != null) {
                stats.put(code, count);
            }
        }
        return stats;
    }

    // --- Helper Methods & Specifications ---

    private Specification<Lead> andSpec(Specification<Lead> current, Specification<Lead> next) {
        if (current == null)
            return next;
        if (next == null)
            return current;
        Specification<Lead> combined = current.and(next);
        return combined != null ? combined : current;
    }

    private User getCurrentUserEntity() throws UnauthorizedException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new UnauthorizedException("User is not authenticated");
        }
        String username = auth.getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourcesNotFoundException("User not found with username: " + username));
    }

    private void validateLeadAssignmentDepartment(User user, Department department) {
        if (user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> RoleType.SUPER_ADMIN.name().equalsIgnoreCase(r.getName())
                        || RoleType.ADMIN.name().equalsIgnoreCase(r.getName()))) {
            return;
        }
        if (user.getDepartments() != null && !user.getDepartments().isEmpty()) {
            boolean matches = user.getDepartments().stream().anyMatch(d -> d.getId().equals(department.getId()));
            if (!matches) {
                log.warn("Assigned user {} is not mapped to lead department {}", user.getUsername(),
                        department.getName());
            }
        }
    }

    private Set<LeadSource> resolveLeadSources(List<UUID> leadSourceIds) {
        if (leadSourceIds == null || leadSourceIds.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Set<LeadSource> sources = new LinkedHashSet<>();
        for (UUID id : leadSourceIds) {
            LeadSource source = leadSourceRepository.findById(id)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException("Lead source not found with id: " + id));
            sources.add(source);
        }
        return sources;
    }

    private Set<Course> resolveCourses(List<UUID> courseIds) {
        if (courseIds == null || courseIds.isEmpty()) {
            return new HashSet<>();
        }
        Set<Course> courses = new HashSet<>();
        for (UUID id : courseIds) {
            Course course = courseRepository.findById(id)
                    .filter(c -> !c.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException("Course not found with id: " + id));
            courses.add(course);
        }
        return courses;
    }

    private Specification<Lead> filterBySources(List<UUID> leadSourceIds) {
        return LeadFilterSpecification.filterBySources(leadSourceIds);
    }

    private Specification<Lead> filterByInterestedCourses(List<UUID> interestedCourseIds) {
        return LeadFilterSpecification.filterByInterestedCourses(interestedCourseIds);
    }

    private Specification<Lead> filterByCourseType(UUID courseTypeId) {
        return LeadFilterSpecification.filterByCourseType(courseTypeId);
    }

    private Specification<Lead> filterByCourse(UUID courseId) {
        return LeadFilterSpecification.filterByCourse(courseId);
    }

    private Specification<Lead> filterWithoutCourse() {
        return LeadFilterSpecification.filterWithoutCourse();
    }

    private LeadStatus resolveInitialStatus(UUID statusId) {
        if (statusId != null) {
            return leadStatusRepository.findById(statusId)
                    .filter(s -> !s.isDeleted() && s.isActive())
                    .orElseThrow(
                            () -> new ResourcesNotFoundException("Active Lead status not found with id: " + statusId));
        }
        return leadStatusRepository.findByCodeIgnoreCase("RAW")
                .filter(s -> !s.isDeleted() && s.isActive())
                .or(() -> leadStatusRepository.findByNameIgnoreCase("Raw").filter(s -> !s.isDeleted() && s.isActive()))
                .orElseGet(() -> {
                    List<LeadStatus> all = leadStatusRepository.findAll();
                    return all.stream().filter(s -> !s.isDeleted() && s.isActive()).findFirst()
                            .orElseThrow(() -> new ResourcesNotFoundException(
                                    "No active Lead Status configured in database"));
                });
    }

    private LeadStatus resolveNewStatus(LeadStatusChangeRequest request) throws BadRequestException {
        if (request.getStatusCode() != null && !request.getStatusCode().isBlank()) {
            String codeOrName = request.getStatusCode().trim();
            Optional<LeadStatus> byCode = leadStatusRepository.findByCodeIgnoreCase(codeOrName)
                    .filter(s -> !s.isDeleted());
            if (byCode.isPresent()) {
                LeadStatus status = byCode.get();
                if (!status.isActive()) {
                    throw new BadRequestException("Cannot assign inactive lead status: " + status.getName());
                }
                return status;
            }
            Optional<LeadStatus> byName = leadStatusRepository.findByNameIgnoreCase(codeOrName)
                    .filter(s -> !s.isDeleted());
            if (byName.isPresent()) {
                LeadStatus status = byName.get();
                if (!status.isActive()) {
                    throw new BadRequestException("Cannot assign inactive lead status: " + status.getName());
                }
                return status;
            }
        }
        if (request.getNewStatusId() != null) {
            LeadStatus status = leadStatusRepository.findById(request.getNewStatusId())
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> new ResourcesNotFoundException(
                            "Lead status not found with id: " + request.getNewStatusId()));
            if (!status.isActive()) {
                throw new BadRequestException("Cannot assign inactive lead status: " + status.getName());
            }
            return status;
        }
        if (request.getStatusCode() != null && !request.getStatusCode().isBlank()) {
            throw new ResourcesNotFoundException("Lead status not found with code: " + request.getStatusCode());
        }
        throw new BadRequestException("newStatusId or statusCode is required to change lead status");
    }

    private Specification<Lead> filterByStatus(UUID statusId) {
        return LeadFilterSpecification.filterByStatus(statusId);
    }

    private Specification<Lead> filterByStatusIds(List<UUID> statusIds) {
        return LeadFilterSpecification.filterByStatusIds(statusIds);
    }

    private List<UUID> resolveStatusHistoryIds(UUID leadStatusHistoryId, List<UUID> leadStatusHistoryIds,
            String leadStatusHistory) {
        Set<UUID> resolvedIds = new HashSet<>();
        if (leadStatusHistoryIds != null) {
            for (UUID id : leadStatusHistoryIds) {
                if (id != null)
                    resolvedIds.add(id);
            }
        }
        if (leadStatusHistoryId != null) {
            resolvedIds.add(leadStatusHistoryId);
        }
        if (leadStatusHistory != null && !leadStatusHistory.trim().isEmpty()) {
            String[] tokens = leadStatusHistory.split(",");
            for (String token : tokens) {
                String trimmed = token.trim();
                if (trimmed.isEmpty())
                    continue;
                try {
                    resolvedIds.add(UUID.fromString(trimmed));
                } catch (IllegalArgumentException e) {
                    leadStatusRepository.findByCodeIgnoreCase(trimmed)
                            .ifPresentOrElse(
                                    s -> resolvedIds.add(s.getId()),
                                    () -> leadStatusRepository.findByNameIgnoreCase(trimmed)
                                            .ifPresent(s -> resolvedIds.add(s.getId())));
                }
            }
        }
        return new ArrayList<>(resolvedIds);
    }

    private Specification<Lead> filterByStatusHistory(List<UUID> statusIds) {
        return LeadFilterSpecification.filterByStatusHistory(statusIds);
    }

    private Specification<Lead> filterByBoard(UUID boardId) {
        return LeadFilterSpecification.filterByBoard(boardId);
    }

    private Specification<Lead> filterByBoardIds(List<UUID> boardIds) {
        return LeadFilterSpecification.filterByBoardIds(boardIds);
    }

    private Specification<Lead> filterByGrade(UUID gradeId) {
        return LeadFilterSpecification.filterByGrade(gradeId);
    }

    private Specification<Lead> filterByGradeIds(List<UUID> gradeIds) {
        return LeadFilterSpecification.filterByGradeIds(gradeIds);
    }

    private Specification<Lead> searchLeads(String keyword) {
        return LeadFilterSpecification.searchLeads(keyword);
    }

    private Specification<Lead> filterByCourseTypeIds(List<UUID> courseTypeIds) {
        return LeadFilterSpecification.filterByCourseTypeIds(courseTypeIds);
    }

    private Specification<Lead> filterByDepartmentIds(List<UUID> departmentIds) {
        return LeadFilterSpecification.filterByDepartmentIds(departmentIds);
    }

    private Specification<Lead> filterByAssignedUserIds(List<UUID> assignedUserIds) {
        return LeadFilterSpecification.filterByAssignedUserIds(assignedUserIds);
    }

    private Specification<Lead> filterByAllotted(Boolean allotted) {
        return LeadFilterSpecification.filterByAllotted(allotted);
    }

    private Specification<Lead> filterByCreatedDateRange(LocalDate startDate, LocalDate endDate) {
        return LeadFilterSpecification.filterByCreatedDateRange(startDate, endDate);
    }

    private Specification<Lead> filterByUpdatedDateRange(LocalDate updatedFrom, LocalDate updatedTo) {
        return LeadFilterSpecification.filterByUpdatedDateRange(updatedFrom, updatedTo);
    }

    private Specification<Lead> filterByAvailedDetails(Boolean isAvailed, UUID availedByUserId,
            List<UUID> availedByUserIds, LocalDate availedFrom, LocalDate availedTo) {
        return LeadFilterSpecification.filterByAvailedDetails(isAvailed, availedByUserId, availedByUserIds, availedFrom,
                availedTo);
    }

    private Specification<Lead> filterByAvailed(Boolean availed) {
        return LeadFilterSpecification.filterByAvailedDetails(availed, null, null, null, null);
    }

    private Specification<Lead> filterByMultiSource(Boolean multiSource) {
        return LeadFilterSpecification.filterByMultiSource(multiSource);
    }

    private void validatePreferredStudyPlace(String preferredState, String preferredCity) throws BadRequestException {
        if ((preferredState == null || preferredState.isBlank())
                && (preferredCity == null || preferredCity.isBlank())) {
            return;
        }
        if (preferredState != null && !preferredState.isBlank()) {
            if (!locationService.isValidState(preferredState)) {
                throw new BadRequestException("Invalid preferred study state: " + preferredState);
            }
            if (preferredCity != null && !preferredCity.isBlank()) {
                if (!locationService.isValidStateAndCity(preferredState, preferredCity)) {
                    throw new BadRequestException("Selected preferred city '" + preferredCity
                            + "' does not belong to state '" + preferredState + "'");
                }
            }
        } else {
            if (preferredCity != null && !preferredCity.isBlank()) {
                throw new BadRequestException(
                        "Preferred study state is required when preferred study city is specified");
            }
        }
    }

    private void validateAndApplyVisitPlanning(Lead lead, Boolean planningToVisit, LocalDate visitDate,
            LocalTime visitTime, String visitRemarks) {
        if (Boolean.TRUE.equals(planningToVisit)) {
            lead.setPlanningToVisitUniversity(true);
            lead.setVisitDate(visitDate);
            lead.setVisitTime(visitTime);
            lead.setVisitRemarks(visitRemarks != null && !visitRemarks.trim().isBlank() ? visitRemarks.trim() : null);
        } else if (planningToVisit != null && !planningToVisit) {
            lead.setPlanningToVisitUniversity(false);
            lead.setVisitDate(null);
            lead.setVisitTime(null);
            lead.setVisitRemarks(null);
        } else if (planningToVisit == null && lead.getPlanningToVisitUniversity() == null) {
            lead.setPlanningToVisitUniversity(false);
            lead.setVisitDate(null);
            lead.setVisitTime(null);
            lead.setVisitRemarks(null);
        }
    }

    @Override
    @Transactional
    public LeadResponse updateRemarks(UUID id, String remarks) throws BadRequestException, UnauthorizedException {
        Lead lead = leadRepository.findById(id)
                .filter(l -> !l.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + id));

        UserDataScope dataScope = leadDataScopeService.getCurrentUserScope();
        leadDataScopeService.validateLeadWriteAccess(lead, dataScope);

        String trimmed = (remarks != null && !remarks.isBlank()) ? remarks.trim() : null;
        lead.setRemarks(trimmed);
        if (trimmed != null && lead.getCurrentStatus() != null) {
            List<LeadStatusHistory> latestHistories = leadStatusHistoryRepository
                    .findByLeadIdOrderByCreatedAtDescIdDesc(lead.getId());
            if (!latestHistories.isEmpty()) {
                LeadStatusHistory latest = latestHistories.get(0);
                if (latest.getNewStatus() != null
                        && latest.getNewStatus().getId().equals(lead.getCurrentStatus().getId())) {
                    latest.setFeedback(trimmed);
                    leadStatusHistoryRepository.save(latest);
                }
            }
        }
        Lead saved = leadRepository.save(lead);
        LeadResponse responseDto = leadMapper.toDto(saved);
        if (trimmed != null) {
            responseDto.setLatestStatusRemark(trimmed);
            responseDto.setRemarks(trimmed);
        }
        return responseDto;
    }

    private LeadResponse enrichWithActionEnforcement(LeadResponse dto, Lead lead, User currentUser) {
        if (dto != null && lead != null) {
            String latestRemark = resolveLatestStatusRemarkForLead(lead);
            if (latestRemark != null && !latestRemark.isBlank()) {
                dto.setLatestStatusRemark(latestRemark);
                dto.setRemarks(latestRemark);
            }
            if (leadActionEnforcementService != null) {
                try {
                    if (currentUser == null) {
                        currentUser = getCurrentUserEntity();
                    }
                    dto.setActionEnforcement(leadActionEnforcementService.checkActionEnforcement(lead, currentUser));
                } catch (Exception ignored) {
                }
            }
        }
        return dto;
    }

    /**
     * Resolves the latest status remark for a batch of leads from
     * LeadStatusHistory.
     * Prioritizes:
     * 1. The most recent non-blank status history entry matching the lead's current
     * status (preferring non-AUTO_PARENT).
     * 2. The most recent non-blank status history entry overall.
     * 3. Fallback to lead.getRemarks().
     */
    private Map<UUID, String> resolveLatestStatusRemarks(List<UUID> leadIds, List<Lead> leads) {
        if (leadStatusHistoryRepository == null || leadIds == null || leadIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, String> result = new HashMap<>();
        List<LeadStatusHistory> histories = leadStatusHistoryRepository
                .findByLeadIdInOrderByCreatedAtDescIdDesc(leadIds);

        Map<UUID, List<LeadStatusHistory>> groupedByLead = histories.stream()
                .filter(h -> h.getLead() != null && h.getLead().getId() != null)
                .collect(Collectors.groupingBy(h -> h.getLead().getId()));

        for (Lead lead : leads) {
            UUID leadId = lead.getId();
            List<LeadStatusHistory> leadHistories = groupedByLead.get(leadId);
            String latestRemark = determineLatestStatusRemark(lead, leadHistories);
            if (latestRemark != null && !latestRemark.isBlank()) {
                result.put(leadId, latestRemark);
            }
        }

        return result;
    }

    private String resolveLatestStatusRemarkForLead(Lead lead) {
        if (leadStatusHistoryRepository == null || lead == null || lead.getId() == null) {
            return (lead != null && lead.getRemarks() != null) ? lead.getRemarks().trim() : null;
        }
        List<LeadStatusHistory> histories = leadStatusHistoryRepository
                .findByLeadIdOrderByCreatedAtDescIdDesc(lead.getId());
        return determineLatestStatusRemark(lead, histories);
    }

    private String determineLatestStatusRemark(Lead lead, List<LeadStatusHistory> leadHistories) {
        if (leadHistories != null && !leadHistories.isEmpty()) {
            UUID currentStatusId = lead.getCurrentStatus() != null ? lead.getCurrentStatus().getId() : null;

            // 1. Look for history matching the current status, preferring human/user
            // remarks over AUTO_PARENT
            if (currentStatusId != null) {
                // First pass: matching current status and NOT AUTO_PARENT with non-blank
                // feedback
                for (LeadStatusHistory h : leadHistories) {
                    if (h.getNewStatus() != null && currentStatusId.equals(h.getNewStatus().getId())) {
                        String fb = h.getFeedback();
                        if (fb != null && !fb.isBlank() && !"AUTO_PARENT".equalsIgnoreCase(h.getTransitionType())) {
                            return fb.trim();
                        }
                    }
                }

                // Second pass: matching current status with any non-blank feedback
                for (LeadStatusHistory h : leadHistories) {
                    if (h.getNewStatus() != null && currentStatusId.equals(h.getNewStatus().getId())) {
                        String fb = h.getFeedback();
                        if (fb != null && !fb.isBlank()) {
                            return fb.trim();
                        }
                    }
                }
            }

            // 2. Fallback to newest history overall with non-blank feedback (preferring
            // non-AUTO_PARENT)
            for (LeadStatusHistory h : leadHistories) {
                String fb = h.getFeedback();
                if (fb != null && !fb.isBlank() && !"AUTO_PARENT".equalsIgnoreCase(h.getTransitionType())) {
                    return fb.trim();
                }
            }

            for (LeadStatusHistory h : leadHistories) {
                String fb = h.getFeedback();
                if (fb != null && !fb.isBlank()) {
                    return fb.trim();
                }
            }
        }

        // 3. Fallback to lead.getRemarks()
        if (lead != null && lead.getRemarks() != null && !lead.getRemarks().isBlank()) {
            return lead.getRemarks().trim();
        }

        return null;
    }

    private boolean isEligibleStatusForDuplicateAutoAllocation(LeadStatus status) {
        if (status == null) {
            return false;
        }
        if (leadActionEnforcementService != null) {
            return leadActionEnforcementService.isDuplicateAutoAllocationEligibleStatus(status);
        }
        Set<LeadStatus> visited = new HashSet<>();
        LeadStatus current = status;
        while (current != null && !visited.contains(current)) {
            visited.add(current);
            String code = current.getCode() != null ? current.getCode().trim().toUpperCase(java.util.Locale.ROOT) : "";
            String name = current.getName() != null ? current.getName().trim().toUpperCase(java.util.Locale.ROOT) : "";
            if ("RAW".equals(code) || "RAW".equals(name)
                    || "BAD".equals(code) || "BAD".equals(name)
                    || "NOT_INTERESTED".equals(code) || "NOT INTERESTED".equals(name)
                    || code.contains("NOT_INTERESTED") || name.contains("NOT INTERESTED")
                    || code.equals("NOT_CONNECTED") || name.equals("NOT CONNECTED")
                    || code.startsWith("NOT_CONNECTED") || name.startsWith("NOT CONNECTED")
                    || code.contains("FINALLY_NOT_CONNECTED") || name.contains("FINALLY NOT CONNECTED")
                    || code.contains("CALL_NOT_CONNECTED") || name.contains("CALL NOT CONNECTED")
                    || code.contains("NOT_REACHABLE") || name.contains("NOT REACHABLE")
                    || code.contains("SWITCHED_OFF") || name.contains("SWITCHED OFF")
                    || code.contains("BUSY") || name.contains("BUSY")) {
                return true;
            }
            current = current.getParentStatus();
        }
        return false;
    }

    private boolean isFollowUpLeadStatus(LeadStatus status) {
        if (status == null) {
            return false;
        }
        if (leadActionEnforcementService != null) {
            return leadActionEnforcementService.isFollowUpLeadStatus(status);
        }
        Set<LeadStatus> visited = new HashSet<>();
        LeadStatus current = status;
        while (current != null && !visited.contains(current)) {
            visited.add(current);
            if (current.isFollowUpStatus()) {
                return true;
            }
            String code = current.getCode() != null ? current.getCode().trim().toUpperCase(java.util.Locale.ROOT) : "";
            String name = current.getName() != null ? current.getName().trim().toUpperCase(java.util.Locale.ROOT) : "";
            if (code.contains("FOLLOW_UP") || code.contains("FOLLOWUP")
                    || name.contains("FOLLOW_UP") || name.contains("FOLLOW-UP") || name.contains("FOLLOW UP") || name.contains("FOLLOWUP")) {
                return true;
            }
            current = current.getParentStatus();
        }
        return false;
    }

    private boolean isAdminOrSuperAdminCreator(User user, UserDataScope dataScope) {
        if (leadActionEnforcementService != null) {
            return leadActionEnforcementService.isAdminOrSuperAdmin(user, dataScope);
        }
        if (dataScope != null && dataScope.isAdmin()) {
            return true;
        }
        if (user != null && user.getRoles() != null) {
            for (com.app.datadistribution.entity.Role role : user.getRoles()) {
                if (role == null || role.getName() == null) continue;
                String name = role.getName().trim().toUpperCase(java.util.Locale.ROOT);
                if ("ADMIN".equals(name) || "SUPER_ADMIN".equals(name) || name.contains("ADMIN")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final class DuplicateCheckedExceptionWrapper extends RuntimeException {
        final Exception checked;

        DuplicateCheckedExceptionWrapper(Exception checked) {
            super(checked);
            this.checked = checked;
        }
    }
}
