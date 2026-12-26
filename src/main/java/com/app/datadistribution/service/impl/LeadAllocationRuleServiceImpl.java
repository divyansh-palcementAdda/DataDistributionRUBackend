package com.app.datadistribution.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.allocation.AllocationAttemptLogResponse;
import com.app.datadistribution.dto.allocation.AllocationEngineConfigResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleFilterOptionsResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleRequest;
import com.app.datadistribution.dto.allocation.AllocationRuleResponse;
import com.app.datadistribution.dto.allocation.ConsideredUserDecisionDTO;
import com.app.datadistribution.dto.allocation.UpdateAllocationEngineConfigRequest;
import com.app.datadistribution.dto.dropdown.CourseDropdownResponse;
import com.app.datadistribution.dto.dropdown.DropdownOptionResponse;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.CrmSetting;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.LeadAllocationAttemptLog;
import com.app.datadistribution.entity.LeadAllocationRule;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.enums.Status;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.repository.BoardRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseTypeRepository;
import com.app.datadistribution.repository.CrmSettingRepository;
import com.app.datadistribution.repository.DepartmentRepository;
import com.app.datadistribution.repository.GradeRepository;
import com.app.datadistribution.repository.LeadAllocationAttemptLogRepository;
import com.app.datadistribution.repository.LeadAllocationRuleRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.repository.StreamRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.engine.LeadDistributionEngine;
import com.app.datadistribution.service.interfaces.ILeadAllocationRuleService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeadAllocationRuleServiceImpl implements ILeadAllocationRuleService {

    private static final Set<String> ALLOWED_RULE_SORT_FIELDS = Set.of(
            "priority", "ruleName", "enabled", "targetType", "createdAt", "updatedAt");
    private static final Set<String> ALLOWED_LOG_SORT_FIELDS = Set.of(
            "attemptTime", "resultStatus", "failureReason", "leadCode", "matchingRulePriority", "createdAt");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final LeadAllocationRuleRepository ruleRepository;
    private final LeadAllocationAttemptLogRepository attemptLogRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final CourseRepository courseRepository;
    private final LeadSourceRepository leadSourceRepository;
    private final GradeRepository gradeRepository;
    private final CourseTypeRepository courseTypeRepository;
    private final StreamRepository streamRepository;

    @Autowired(required = false)
    private CrmSettingRepository crmSettingRepository;

    @Autowired(required = false)
    private ProgramRepository programRepository;

    @Autowired(required = false)
    private BoardRepository boardRepository;

    public void setCrmSettingRepository(CrmSettingRepository crmSettingRepository) {
        this.crmSettingRepository = crmSettingRepository;
    }

    public void setProgramRepository(ProgramRepository programRepository) {
        this.programRepository = programRepository;
    }

    public void setBoardRepository(BoardRepository boardRepository) {
        this.boardRepository = boardRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<AllocationRuleResponse> getRules(
            int page,
            int size,
            String sortBy,
            String sortDir,
            String search,
            Boolean enabled,
            AllocationTargetType targetType,
            UUID courseId,
            UUID programId,
            UUID leadSourceId,
            UUID gradeId,
            UUID courseTypeId,
            UUID boardId,
            UUID streamId) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSortBy = ALLOWED_RULE_SORT_FIELDS.contains(sortBy) ? sortBy : "priority";
        Sort.Direction direction = "DESC".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Sort sort = Sort.by(direction, safeSortBy).and(Sort.by(Sort.Direction.ASC, "createdAt"));
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        Specification<LeadAllocationRule> spec = (root, query, cb) -> {
            if (query != null) {
                query.distinct(true);
            }
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("ruleName")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern)));
            }
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            if (targetType != null) {
                predicates.add(cb.equal(root.get("targetType"), targetType));
            }
            if (courseId != null) {
                Join<LeadAllocationRule, Course> courseJoin = root.join("courses", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("course").get("id"), courseId),
                        cb.equal(courseJoin.get("id"), courseId)));
            }
            if (programId != null) {
                Join<LeadAllocationRule, Program> programJoin = root.join("programs", JoinType.LEFT);
                predicates.add(cb.equal(programJoin.get("id"), programId));
            }
            if (leadSourceId != null) {
                Join<LeadAllocationRule, LeadSource> sourceJoin = root.join("leadSources", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("leadSource").get("id"), leadSourceId),
                        cb.equal(sourceJoin.get("id"), leadSourceId)));
            }
            if (gradeId != null) {
                Join<LeadAllocationRule, Grade> gradeJoin = root.join("grades", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("grade").get("id"), gradeId),
                        cb.equal(gradeJoin.get("id"), gradeId)));
            }
            if (courseTypeId != null) {
                Join<LeadAllocationRule, CourseType> ctJoin = root.join("courseTypes", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("courseType").get("id"), courseTypeId),
                        cb.equal(ctJoin.get("id"), courseTypeId)));
            }
            if (boardId != null) {
                Join<LeadAllocationRule, Board> boardJoin = root.join("boards", JoinType.LEFT);
                predicates.add(cb.equal(boardJoin.get("id"), boardId));
            }
            if (streamId != null) {
                Join<LeadAllocationRule, Stream> streamJoin = root.join("streams", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("stream").get("id"), streamId),
                        cb.equal(streamJoin.get("id"), streamId)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<LeadAllocationRule> pageResult = ruleRepository.findAll(spec, pageable);
        List<AllocationRuleResponse> content = pageResult.getContent().stream()
                .map(this::toRuleResponse)
                .toList();
        return PageResponseDTO.of(content, pageResult);
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationRuleFilterOptionsResponse getSynchronizedFilterOptions(
            List<UUID> programIds,
            List<UUID> courseIds,
            List<UUID> courseTypeIds,
            List<UUID> boardIds,
            List<UUID> streamIds) {

        Set<UUID> selP = cleanIdSet(programIds);
        Set<UUID> selC = cleanIdSet(courseIds);
        Set<UUID> selCT = cleanIdSet(courseTypeIds);

        List<Program> allPrograms = programRepository != null
                ? programRepository.findAllByStatusAndIsDeletedFalseOrderByNameAsc(Status.ACTIVE)
                : Collections.emptyList();
        List<Course> activeCourses = loadAllActiveCourses();
        List<CourseType> allCourseTypes = courseTypeRepository.findAll().stream()
                .filter(ct -> ct != null && ct.getStatus() == Status.ACTIVE && !ct.isDeleted())
                .sorted(Comparator.comparing(CourseType::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        List<Board> allBoards = boardRepository != null
                ? boardRepository.findAll().stream()
                        .filter(b -> b != null && b.isActive() && !b.isDeleted())
                        .sorted(Comparator.comparing(Board::getDisplayOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                                .thenComparing(Board::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                        .toList()
                : Collections.emptyList();
        List<Stream> allStreams = streamRepository.findAll().stream()
                .filter(s -> s != null && s.isActive() && !s.isDeleted())
                .sorted(Comparator.comparing(Stream::getDisplayOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Stream::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        List<Grade> allGrades = gradeRepository.findAll().stream()
                .filter(g -> g != null && g.isActive() && !g.isDeleted())
                .sorted(Comparator.comparing(Grade::getDisplayOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Grade::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        List<LeadSource> allLeadSources = leadSourceRepository.findAll().stream()
                .filter(s -> s != null && s.isActive() && !s.isDeleted())
                .sorted(Comparator.comparing(LeadSource::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();

        // Build canonical Program <-> Course -> CourseType lookup maps
        Map<UUID, Set<UUID>> courseToPrograms = new HashMap<>();
        Map<UUID, UUID> courseToCourseType = new HashMap<>();
        Map<UUID, Course> courseById = new HashMap<>();
        for (Course c : activeCourses) {
            if (c.getId() == null) continue;
            courseById.put(c.getId(), c);
            Set<UUID> mappedP = new LinkedHashSet<>();
            if (c.getPrograms() != null) {
                for (Program p : c.getPrograms()) {
                    if (p != null && !p.isDeleted() && p.isActive() && p.getId() != null) {
                        mappedP.add(p.getId());
                    }
                }
            }
            courseToPrograms.put(c.getId(), mappedP);
            if (c.getCourseType() != null && !c.getCourseType().isDeleted() && c.getCourseType().getId() != null) {
                courseToCourseType.put(c.getId(), c.getCourseType().getId());
            }
        }
        // Fallback from Program -> Courses in case lazy side wasn't hydrated on Course
        for (Program p : allPrograms) {
            if (p.getId() == null || p.getCourses() == null) continue;
            for (Course c : p.getCourses()) {
                if (c != null && !c.isDeleted() && c.isActive() && c.getId() != null) {
                    courseToPrograms.computeIfAbsent(c.getId(), k -> new LinkedHashSet<>()).add(p.getId());
                }
            }
        }

        // 1. Eligible Courses filtered by selected Programs & Course Types
        List<Course> filteredCourses = activeCourses.stream()
                .filter(c -> selP.isEmpty() || courseToPrograms.getOrDefault(c.getId(), Collections.emptySet()).stream().anyMatch(selP::contains))
                .filter(c -> selCT.isEmpty() || selCT.contains(courseToCourseType.get(c.getId())))
                .toList();
        Set<UUID> eligibleCourseIds = filteredCourses.stream().map(Course::getId).collect(Collectors.toSet());

        // 2. Eligible Programs filtered by selected Courses (or Course Types when Courses unselected)
        Set<UUID> eligibleProgramIds;
        if (!selC.isEmpty()) {
            eligibleProgramIds = new LinkedHashSet<>();
            List<UUID> matchingSelCourses = selC.stream().filter(eligibleCourseIds::contains).toList();
            Collection<UUID> sourceCourseIdsForPrograms = matchingSelCourses.isEmpty() ? selC : matchingSelCourses;
            for (UUID cid : sourceCourseIdsForPrograms) {
                eligibleProgramIds.addAll(courseToPrograms.getOrDefault(cid, Collections.emptySet()));
            }
        } else if (!selCT.isEmpty()) {
            eligibleProgramIds = new LinkedHashSet<>();
            for (Course c : activeCourses) {
                UUID ctId = courseToCourseType.get(c.getId());
                if (ctId != null && selCT.contains(ctId)) {
                    eligibleProgramIds.addAll(courseToPrograms.getOrDefault(c.getId(), Collections.emptySet()));
                }
            }
        } else {
            eligibleProgramIds = allPrograms.stream().map(Program::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        }

        // 3. Eligible Course Types filtered by selected Courses (or Programs when Courses unselected)
        Set<UUID> eligibleCourseTypeIds;
        if (!selC.isEmpty()) {
            eligibleCourseTypeIds = new LinkedHashSet<>();
            List<UUID> matchingSelCourses = selC.stream().filter(eligibleCourseIds::contains).toList();
            Collection<UUID> sourceCourseIdsForTypes = matchingSelCourses.isEmpty() ? selC : matchingSelCourses;
            for (UUID cid : sourceCourseIdsForTypes) {
                UUID ctId = courseToCourseType.get(cid);
                if (ctId != null) eligibleCourseTypeIds.add(ctId);
            }
        } else if (!selP.isEmpty()) {
            eligibleCourseTypeIds = new LinkedHashSet<>();
            for (Course c : activeCourses) {
                Set<UUID> progs = courseToPrograms.getOrDefault(c.getId(), Collections.emptySet());
                if (progs.stream().anyMatch(selP::contains)) {
                    UUID ctId = courseToCourseType.get(c.getId());
                    if (ctId != null) eligibleCourseTypeIds.add(ctId);
                }
            }
        } else {
            eligibleCourseTypeIds = allCourseTypes.stream().map(CourseType::getId).collect(Collectors.toCollection(LinkedHashSet::new));
        }

        // 4. Identify invalid selections so UI never silently retains incompatible combinations
        List<UUID> invalidProgramIds = selP.stream().filter(id -> !eligibleProgramIds.contains(id)).toList();
        List<UUID> invalidCourseIds = selC.stream().filter(id -> !eligibleCourseIds.contains(id)).toList();
        List<UUID> invalidCourseTypeIds = selCT.stream().filter(id -> !eligibleCourseTypeIds.contains(id)).toList();
        List<String> warnings = new ArrayList<>();
        if (!invalidCourseIds.isEmpty()) {
            warnings.add("Selected course(s) are incompatible with current Program / Course Type selection.");
        }
        if (!invalidProgramIds.isEmpty()) {
            warnings.add("Selected program(s) have no courses matching current Course / Course Type selection.");
        }
        if (!invalidCourseTypeIds.isEmpty()) {
            warnings.add("Selected course type(s) have no courses matching current Program / Course selection.");
        }

        List<DropdownOptionResponse> programOptions = allPrograms.stream()
                .filter(p -> eligibleProgramIds.contains(p.getId()))
                .map(p -> DropdownOptionResponse.builder().id(p.getId()).name(p.getName()).code(p.getCode()).build())
                .toList();

        List<CourseDropdownResponse> courseOptions = filteredCourses.stream()
                .map(c -> CourseDropdownResponse.builder()
                        .id(c.getId())
                        .name(c.getCourseName())
                        .code(c.getCourseCode())
                        .courseTypeId(c.getCourseType() != null ? c.getCourseType().getId() : null)
                        .courseTypeName(c.getCourseType() != null ? c.getCourseType().getName() : null)
                        .programIds(new ArrayList<>(courseToPrograms.getOrDefault(c.getId(), Collections.emptySet())))
                        .build())
                .toList();

        List<DropdownOptionResponse> courseTypeOptions = allCourseTypes.stream()
                .filter(ct -> eligibleCourseTypeIds.contains(ct.getId()))
                .map(ct -> DropdownOptionResponse.builder().id(ct.getId()).name(ct.getName()).code(null).build())
                .toList();

        // Specialization (Board) and Stream have no schema FK to Program/Course/CourseType;
        // return canonical active options without inventing text-based relationship inference.
        List<DropdownOptionResponse> boardOptions = allBoards.stream()
                .map(b -> DropdownOptionResponse.builder().id(b.getId()).name(b.getName()).code(b.getCode()).build())
                .toList();
        List<DropdownOptionResponse> streamOptions = allStreams.stream()
                .map(s -> DropdownOptionResponse.builder().id(s.getId()).name(s.getName()).code(s.getCode()).build())
                .toList();
        List<DropdownOptionResponse> gradeOptions = allGrades.stream()
                .map(g -> DropdownOptionResponse.builder().id(g.getId()).name(g.getName()).code(g.getCode()).build())
                .toList();
        List<DropdownOptionResponse> sourceOptions = allLeadSources.stream()
                .map(s -> DropdownOptionResponse.builder().id(s.getId()).name(s.getName()).code(s.getCode()).build())
                .toList();

        return AllocationRuleFilterOptionsResponse.builder()
                .programs(programOptions)
                .courses(courseOptions)
                .courseTypes(courseTypeOptions)
                .boards(boardOptions)
                .streams(streamOptions)
                .grades(gradeOptions)
                .leadSources(sourceOptions)
                .invalidProgramIds(invalidProgramIds)
                .invalidCourseIds(invalidCourseIds)
                .invalidCourseTypeIds(invalidCourseTypeIds)
                .warnings(warnings)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationRuleResponse getRuleById(UUID id) {
        LeadAllocationRule rule = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        return toRuleResponse(rule);
    }

    @Override
    @Transactional
    public AllocationRuleResponse createRule(AllocationRuleRequest request) throws BadRequestException {
        LeadAllocationRule rule = new LeadAllocationRule();
        applyAndValidateRuleRequest(rule, request, null);
        rule.setCreatedBy(resolveCurrentActor());
        rule.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(rule);
        log.info("Created lead allocation rule '{}' (id={}, priority={}, targetType={})",
                saved.getRuleName(), saved.getId(), saved.getPriority(), saved.getTargetType());
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public AllocationRuleResponse updateRule(UUID id, AllocationRuleRequest request) throws BadRequestException {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        applyAndValidateRuleRequest(existing, request, id);
        existing.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(existing);
        log.info("Updated lead allocation rule '{}' (id={}, priority={}, enabled={})",
                saved.getRuleName(), saved.getId(), saved.getPriority(), saved.isEnabled());
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public AllocationRuleResponse toggleRuleStatus(UUID id, boolean enabled) {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        existing.setEnabled(enabled);
        existing.setUpdatedBy(resolveCurrentActor());
        LeadAllocationRule saved = ruleRepository.saveAndFlush(existing);
        log.info("Toggled allocation rule '{}' (id={}) enabled={}", saved.getRuleName(), saved.getId(), enabled);
        return toRuleResponse(saved);
    }

    @Override
    @Transactional
    public void deleteRule(UUID id) {
        LeadAllocationRule existing = ruleRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Allocation rule not found with id: " + id));
        existing.setDeleted(true);
        existing.setEnabled(false);
        existing.setUpdatedBy(resolveCurrentActor());
        ruleRepository.saveAndFlush(existing);
        log.info("Deleted allocation rule '{}' (id={})", existing.getRuleName(), existing.getId());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponseDTO<AllocationAttemptLogResponse> getAttemptLogs(
            int page,
            int size,
            String sortBy,
            String sortDir,
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String safeSortBy = ALLOWED_LOG_SORT_FIELDS.contains(sortBy) ? sortBy : "attemptTime";
        Sort.Direction direction = "ASC".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(direction, safeSortBy));

        Specification<LeadAllocationAttemptLog> spec = buildAttemptLogSpecification(
                fromDate, toDate, leadId, search, leadSourceId, courseId,
                departmentId, userId, ruleId, resultStatus, failureReason);

        Page<LeadAllocationAttemptLog> pageResult = attemptLogRepository.findAll(spec, pageable);
        List<AllocationAttemptLogResponse> content = pageResult.getContent().stream()
                .map(this::toLogResponse)
                .toList();
        return PageResponseDTO.of(content, pageResult);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportAttemptLogsCsv(
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        Specification<LeadAllocationAttemptLog> spec = buildAttemptLogSpecification(
                fromDate, toDate, leadId, search, leadSourceId, courseId,
                departmentId, userId, ruleId, resultStatus, failureReason);

        List<LeadAllocationAttemptLog> logs = attemptLogRepository.findAll(
                spec, PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "attemptTime"))).getContent();

        StringBuilder sb = new StringBuilder();
        sb.append("Attempt Time,Lead Code,Source,Program,Course,Grade,Course Type,Specialization,Stream,Matching Rule,Priority,Target Type,Target User,Target Department,Result Status,Assigned User,Failure Reason,Skipped Users,Details\n");
        for (LeadAllocationAttemptLog entry : logs) {
            sb.append(csvCell(entry.getAttemptTime() != null ? entry.getAttemptTime().toString() : "")).append(',')
                    .append(csvCell(entry.getLeadCode())).append(',')
                    .append(csvCell(entry.getLeadSourceName())).append(',')
                    .append(csvCell(entry.getProgramName())).append(',')
                    .append(csvCell(entry.getCourseName())).append(',')
                    .append(csvCell(entry.getGradeName())).append(',')
                    .append(csvCell(entry.getCourseTypeName())).append(',')
                    .append(csvCell(entry.getBoardName())).append(',')
                    .append(csvCell(entry.getStreamName())).append(',')
                    .append(csvCell(entry.getMatchingRuleName())).append(',')
                    .append(csvCell(entry.getMatchingRulePriority() != null ? entry.getMatchingRulePriority().toString() : "")).append(',')
                    .append(csvCell(entry.getTargetType() != null ? entry.getTargetType().name() : "")).append(',')
                    .append(csvCell(entry.getTargetUserName())).append(',')
                    .append(csvCell(entry.getTargetDepartmentName())).append(',')
                    .append(csvCell(entry.getResultStatus() != null ? entry.getResultStatus().name() : "")).append(',')
                    .append(csvCell(entry.getAssignedUserName())).append(',')
                    .append(csvCell(entry.getFailureReason() != null ? entry.getFailureReason().name() : "")).append(',')
                    .append(csvCell(entry.getSkippedUsersCount() != null ? entry.getSkippedUsersCount().toString() : "0")).append(',')
                    .append(csvCell(entry.getFailureDetails())).append('\n');
        }
        return sb.toString();
    }

    @Override
    @Transactional(readOnly = true)
    public AllocationEngineConfigResponse getConfiguration() {
        CrmSetting setting = crmSettingRepository != null
                ? crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
                        LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED).orElse(null)
                : null;
        boolean enabled = setting == null || setting.getSettingValue() == null
                || !"false".equalsIgnoreCase(setting.getSettingValue().trim());
        return AllocationEngineConfigResponse.builder()
                .rulesEngineEnabled(enabled)
                .maxDailyFollowUps(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                .maxCurrentRawLeads(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                .updatedAt(setting != null ? setting.getUpdatedAt() : null)
                .updatedBy(setting != null ? setting.getUpdatedBy() : null)
                .build();
    }

    @Override
    @Transactional
    public AllocationEngineConfigResponse updateConfiguration(UpdateAllocationEngineConfigRequest request)
            throws BadRequestException {
        if (request == null || request.getRulesEngineEnabled() == null) {
            throw new BadRequestException("rulesEngineEnabled value is required.");
        }
        if (crmSettingRepository == null) {
            throw new BadRequestException("CRM settings repository is unavailable.");
        }
        String actor = resolveCurrentActor();
        CrmSetting setting = crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
                        LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
                .orElseGet(() -> CrmSetting.builder()
                        .settingKey(LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
                        .description("Controls whether the dynamic CRM lead auto-allocation rules engine evaluates incoming unallocated leads.")
                        .build());
        setting.setSettingValue(String.valueOf(request.getRulesEngineEnabled()));
        setting.setUpdatedBy(actor);
        if (setting.getCreatedBy() == null) {
            setting.setCreatedBy(actor);
        }
        CrmSetting saved = crmSettingRepository.saveAndFlush(setting);

        return AllocationEngineConfigResponse.builder()
                .rulesEngineEnabled(request.getRulesEngineEnabled())
                .maxDailyFollowUps(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS)
                .maxCurrentRawLeads(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS)
                .updatedAt(saved.getUpdatedAt())
                .updatedBy(saved.getUpdatedBy())
                .build();
    }

    private void applyAndValidateRuleRequest(LeadAllocationRule rule, AllocationRuleRequest request, UUID excludingRuleId)
            throws BadRequestException {
        if (request == null) {
            throw new BadRequestException("Allocation rule payload cannot be null.");
        }
        String ruleName = request.getRuleName() != null ? request.getRuleName().trim() : "";
        if (ruleName.isEmpty()) {
            throw new BadRequestException("Rule name is required.");
        }
        if (request.getPriority() == null || request.getPriority() < 1) {
            throw new BadRequestException("Priority must be an integer >= 1.");
        }
        if (request.getTargetType() == null) {
            throw new BadRequestException("Allocation target type (USER or DEPARTMENT) is required.");
        }

        User primaryUser = null;
        Set<User> targetUsers = new LinkedHashSet<>();
        Department primaryDepartment = null;
        Set<Department> targetDepartments = new LinkedHashSet<>();

        if (request.getTargetType() == AllocationTargetType.USER) {
            List<UUID> requestedUserIds = request.resolveEffectiveTargetUserIds();
            if (requestedUserIds.isEmpty()) {
                throw new BadRequestException("At least one target user ID is required when target type is USER.");
            }
            for (UUID uid : requestedUserIds) {
                User resolvedUser = userRepository.findById(uid)
                        .filter(u -> !u.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Target user not found with id: " + uid));
                if (!resolvedUser.isActive() || resolvedUser.isLocked()) {
                    throw new BadRequestException("Target user '" + resolvedUser.getUsername() + "' is inactive or locked.");
                }
                if (!isEligibleLeadReceiver(resolvedUser)) {
                    throw new BadRequestException("Target user '" + resolvedUser.getUsername() + "' does not have a lead-receiving role.");
                }
                targetUsers.add(resolvedUser);
            }
            if (targetUsers.size() == 1) {
                primaryUser = targetUsers.iterator().next();
            }
        } else if (request.getTargetType() == AllocationTargetType.DEPARTMENT) {
            List<UUID> requestedDeptIds = request.resolveEffectiveTargetDepartmentIds();
            if (requestedDeptIds.isEmpty()) {
                throw new BadRequestException("At least one target department ID is required when target type is DEPARTMENT.");
            }
            for (UUID did : requestedDeptIds) {
                Department resolvedDept = departmentRepository.findById(did)
                        .filter(d -> !d.isDeleted())
                        .orElseThrow(() -> new BadRequestException("Target department not found with id: " + did));
                if (!resolvedDept.isActive()) {
                    throw new BadRequestException("Target department '" + resolvedDept.getName() + "' is inactive.");
                }
                targetDepartments.add(resolvedDept);
            }
            if (targetDepartments.size() == 1) {
                primaryDepartment = targetDepartments.iterator().next();
            }
        }

        Set<Program> programs = resolvePrograms(request.resolveEffectiveProgramIds());
        Set<Course> courses = resolveCourses(request.resolveEffectiveCourseIds());
        Set<CourseType> courseTypes = resolveCourseTypes(request.resolveEffectiveCourseTypeIds());
        Set<Board> boards = resolveBoards(request.resolveEffectiveBoardIds());
        Set<Stream> streams = resolveStreams(request.resolveEffectiveStreamIds());
        Set<Grade> grades = resolveGrades(request.resolveEffectiveGradeIds());
        Set<LeadSource> leadSources = resolveLeadSources(request.resolveEffectiveLeadSourceIds());

        validateCanonicalConditionRelationships(programs, courses, courseTypes);

        Set<UUID> requestedProgramIds = extractIds(programs, Program::getId);
        Set<UUID> requestedCourseIds = extractIds(courses, Course::getId);
        Set<UUID> requestedCourseTypeIds = extractIds(courseTypes, CourseType::getId);
        Set<UUID> requestedBoardIds = extractIds(boards, Board::getId);
        Set<UUID> requestedStreamIds = extractIds(streams, Stream::getId);
        Set<UUID> requestedGradeIds = extractIds(grades, Grade::getId);
        Set<UUID> requestedSourceIds = extractIds(leadSources, LeadSource::getId);

        List<LeadAllocationRule> existingRules = ruleRepository.findByIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc();
        for (LeadAllocationRule other : existingRules) {
            if (other == null || Objects.equals(other.getId(), excludingRuleId)) {
                continue;
            }
            if (other.getRuleName() != null && other.getRuleName().trim().equalsIgnoreCase(ruleName)) {
                throw new BadRequestException("An allocation rule with name '" + ruleName + "' already exists.");
            }
            boolean sameConditions = Objects.equals(extractIds(other.resolveEffectivePrograms(), Program::getId), requestedProgramIds)
                    && Objects.equals(extractIds(other.resolveEffectiveCourses(), Course::getId), requestedCourseIds)
                    && Objects.equals(extractIds(other.resolveEffectiveCourseTypes(), CourseType::getId), requestedCourseTypeIds)
                    && Objects.equals(extractIds(other.resolveEffectiveBoards(), Board::getId), requestedBoardIds)
                    && Objects.equals(extractIds(other.resolveEffectiveStreams(), Stream::getId), requestedStreamIds)
                    && Objects.equals(extractIds(other.resolveEffectiveGrades(), Grade::getId), requestedGradeIds)
                    && Objects.equals(extractIds(other.resolveEffectiveLeadSources(), LeadSource::getId), requestedSourceIds);
            if (sameConditions && Objects.equals(other.getPriority(), request.getPriority())) {
                throw new BadRequestException(
                        "Duplicate rule configuration: rule '" + other.getRuleName()
                                + "' already uses the exact same conditions at priority " + request.getPriority() + ".");
            }
        }

        rule.setRuleName(ruleName);
        rule.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        rule.setEnabled(request.getEnabled() == null || request.getEnabled());
        rule.setPriority(request.getPriority());
        rule.setTargetType(request.getTargetType());
        rule.setTargetUser(primaryUser);
        rule.setTargetUsers(targetUsers);
        rule.setTargetDepartment(primaryDepartment);
        rule.setTargetDepartments(targetDepartments);

        rule.setPrograms(programs);
        rule.setCourses(courses);
        rule.setCourse(courses.size() == 1 ? courses.iterator().next() : null);
        rule.setCourseTypes(courseTypes);
        rule.setCourseType(courseTypes.size() == 1 ? courseTypes.iterator().next() : null);
        rule.setBoards(boards);
        rule.setStreams(streams);
        rule.setStream(streams.size() == 1 ? streams.iterator().next() : null);
        rule.setGrades(grades);
        rule.setGrade(grades.size() == 1 ? grades.iterator().next() : null);
        rule.setLeadSources(leadSources);
        rule.setLeadSource(leadSources.size() == 1 ? leadSources.iterator().next() : null);
    }

    private Specification<LeadAllocationAttemptLog> buildAttemptLogSpecification(
            LocalDate fromDate,
            LocalDate toDate,
            UUID leadId,
            String search,
            UUID leadSourceId,
            UUID courseId,
            UUID departmentId,
            UUID userId,
            UUID ruleId,
            AllocationAttemptStatus resultStatus,
            AllocationFailureReason failureReason) {

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("isDeleted"), false));
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("attemptTime"), fromDate.atStartOfDay()));
            }
            if (toDate != null) {
                predicates.add(cb.lessThan(root.get("attemptTime"), toDate.plusDays(1).atStartOfDay()));
            }
            if (leadId != null) {
                predicates.add(cb.equal(root.get("leadId"), leadId));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("leadCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("matchingRuleName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("assignedUserName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("failureDetails"), "")), pattern)));
            }
            if (leadSourceId != null) {
                predicates.add(cb.equal(root.get("leadSourceId"), leadSourceId));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("courseId"), courseId));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("targetDepartmentId"), departmentId));
            }
            if (userId != null) {
                predicates.add(cb.or(
                        cb.equal(root.get("assignedUserId"), userId),
                        cb.equal(root.get("targetUserId"), userId)));
            }
            if (ruleId != null) {
                predicates.add(cb.equal(root.get("matchingRuleId"), ruleId));
            }
            if (resultStatus != null) {
                predicates.add(cb.equal(root.get("resultStatus"), resultStatus));
            }
            if (failureReason != null) {
                predicates.add(cb.equal(root.get("failureReason"), failureReason));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private AllocationRuleResponse toRuleResponse(LeadAllocationRule rule) {
        Set<User> effectiveUsers = rule.resolveEffectiveTargetUsers();
        List<AllocationRuleResponse.TargetUserSummary> userSummaries = effectiveUsers.stream()
                .map(u -> AllocationRuleResponse.TargetUserSummary.builder()
                        .id(u.getId())
                        .name(formatUserName(u))
                        .username(u.getUsername())
                        .departmentNames(formatUserDepartments(u))
                        .build())
                .toList();
        List<UUID> userIds = userSummaries.stream()
                .map(AllocationRuleResponse.TargetUserSummary::getId)
                .toList();

        Set<Department> effectiveDepts = rule.resolveEffectiveTargetDepartments();
        List<AllocationRuleResponse.TargetDepartmentSummary> deptSummaries = effectiveDepts.stream()
                .map(d -> AllocationRuleResponse.TargetDepartmentSummary.builder()
                        .id(d.getId())
                        .name(d.getName())
                        .code(d.getCode())
                        .build())
                .toList();
        List<UUID> deptIds = deptSummaries.stream()
                .map(AllocationRuleResponse.TargetDepartmentSummary::getId)
                .toList();

        UUID singleUserId = userSummaries.size() == 1 ? userSummaries.get(0).getId() : null;
        String joinedUserNames = userSummaries.isEmpty() ? null
                : userSummaries.stream().map(AllocationRuleResponse.TargetUserSummary::getName).collect(Collectors.joining(", "));
        String singleUsername = userSummaries.size() == 1 ? userSummaries.get(0).getUsername() : null;

        UUID singleDeptId = deptSummaries.size() == 1 ? deptSummaries.get(0).getId() : null;
        String joinedDeptNames = deptSummaries.isEmpty() ? null
                : deptSummaries.stream().map(AllocationRuleResponse.TargetDepartmentSummary::getName).collect(Collectors.joining(", "));

        List<AllocationRuleResponse.ConditionOptionSummary> programSummaries = toConditionSummaries(
                rule.resolveEffectivePrograms(), Program::getId, Program::getName, Program::getCode);
        List<AllocationRuleResponse.ConditionOptionSummary> courseSummaries = toConditionSummaries(
                rule.resolveEffectiveCourses(), Course::getId, Course::getCourseName, Course::getCourseCode);
        List<AllocationRuleResponse.ConditionOptionSummary> courseTypeSummaries = toConditionSummaries(
                rule.resolveEffectiveCourseTypes(), CourseType::getId, CourseType::getName, ct -> null);
        List<AllocationRuleResponse.ConditionOptionSummary> boardSummaries = toConditionSummaries(
                rule.resolveEffectiveBoards(), Board::getId, Board::getName, Board::getCode);
        List<AllocationRuleResponse.ConditionOptionSummary> streamSummaries = toConditionSummaries(
                rule.resolveEffectiveStreams(), Stream::getId, Stream::getName, Stream::getCode);
        List<AllocationRuleResponse.ConditionOptionSummary> gradeSummaries = toConditionSummaries(
                rule.resolveEffectiveGrades(), Grade::getId, Grade::getName, Grade::getCode);
        List<AllocationRuleResponse.ConditionOptionSummary> sourceSummaries = toConditionSummaries(
                rule.resolveEffectiveLeadSources(), LeadSource::getId, LeadSource::getName, LeadSource::getCode);

        return AllocationRuleResponse.builder()
                .id(rule.getId())
                .ruleName(rule.getRuleName())
                .description(rule.getDescription())
                .enabled(rule.isEnabled())
                .priority(rule.getPriority())
                .specificityCount(rule.getSpecificityCount())
                .targetType(rule.getTargetType())
                .targetUserId(singleUserId)
                .targetUserName(joinedUserNames)
                .targetUserUsername(singleUsername)
                .targetUserIds(userIds)
                .targetUsers(userSummaries)
                .targetDepartmentId(singleDeptId)
                .targetDepartmentName(joinedDeptNames)
                .targetDepartmentIds(deptIds)
                .targetDepartments(deptSummaries)
                .programId(singleSummaryId(programSummaries))
                .programName(joinSummaryNames(programSummaries))
                .programIds(extractSummaryIds(programSummaries))
                .programs(programSummaries)
                .courseId(singleSummaryId(courseSummaries))
                .courseName(joinSummaryNames(courseSummaries))
                .courseIds(extractSummaryIds(courseSummaries))
                .courses(courseSummaries)
                .leadSourceId(singleSummaryId(sourceSummaries))
                .leadSourceName(joinSummaryNames(sourceSummaries))
                .leadSourceIds(extractSummaryIds(sourceSummaries))
                .leadSources(sourceSummaries)
                .gradeId(singleSummaryId(gradeSummaries))
                .gradeName(joinSummaryNames(gradeSummaries))
                .gradeIds(extractSummaryIds(gradeSummaries))
                .grades(gradeSummaries)
                .courseTypeId(singleSummaryId(courseTypeSummaries))
                .courseTypeName(joinSummaryNames(courseTypeSummaries))
                .courseTypeIds(extractSummaryIds(courseTypeSummaries))
                .courseTypes(courseTypeSummaries)
                .boardId(singleSummaryId(boardSummaries))
                .boardName(joinSummaryNames(boardSummaries))
                .boardIds(extractSummaryIds(boardSummaries))
                .boards(boardSummaries)
                .streamId(singleSummaryId(streamSummaries))
                .streamName(joinSummaryNames(streamSummaries))
                .streamIds(extractSummaryIds(streamSummaries))
                .streams(streamSummaries)
                .createdAt(rule.getCreatedAt())
                .createdBy(rule.getCreatedBy())
                .updatedAt(rule.getUpdatedAt())
                .updatedBy(rule.getUpdatedBy())
                .build();
    }

    private String formatUserDepartments(User user) {
        if (user == null || user.getDepartments() == null || user.getDepartments().isEmpty()) {
            return "";
        }
        return user.getDepartments().stream()
                .filter(d -> d != null && !d.isDeleted() && d.isActive())
                .map(Department::getName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
    }

    private AllocationAttemptLogResponse toLogResponse(LeadAllocationAttemptLog logEntry) {
        List<ConsideredUserDecisionDTO> users = Collections.emptyList();
        if (logEntry.getConsideredUsersJson() != null && !logEntry.getConsideredUsersJson().isBlank()) {
            try {
                users = OBJECT_MAPPER.readValue(
                        logEntry.getConsideredUsersJson(),
                        new TypeReference<List<ConsideredUserDecisionDTO>>() {});
            } catch (Exception e) {
                log.warn("Failed to deserialize consideredUsersJson for log {}: {}", logEntry.getId(), e.getMessage());
            }
        }
        return AllocationAttemptLogResponse.builder()
                .id(logEntry.getId())
                .leadId(logEntry.getLeadId())
                .leadCode(logEntry.getLeadCode())
                .leadSourceId(logEntry.getLeadSourceId())
                .leadSourceName(logEntry.getLeadSourceName())
                .courseId(logEntry.getCourseId())
                .courseName(logEntry.getCourseName())
                .programId(logEntry.getProgramId())
                .programName(logEntry.getProgramName())
                .boardId(logEntry.getBoardId())
                .boardName(logEntry.getBoardName())
                .gradeId(logEntry.getGradeId())
                .gradeName(logEntry.getGradeName())
                .courseTypeId(logEntry.getCourseTypeId())
                .courseTypeName(logEntry.getCourseTypeName())
                .streamId(logEntry.getStreamId())
                .streamName(logEntry.getStreamName())
                .matchingRuleId(logEntry.getMatchingRuleId())
                .matchingRuleName(logEntry.getMatchingRuleName())
                .matchingRulePriority(logEntry.getMatchingRulePriority())
                .targetType(logEntry.getTargetType())
                .targetUserId(logEntry.getTargetUserId())
                .targetUserName(logEntry.getTargetUserName())
                .targetDepartmentId(logEntry.getTargetDepartmentId())
                .targetDepartmentName(logEntry.getTargetDepartmentName())
                .attemptTime(logEntry.getAttemptTime())
                .resultStatus(logEntry.getResultStatus())
                .assignedUserId(logEntry.getAssignedUserId())
                .assignedUserName(logEntry.getAssignedUserName())
                .failureReason(logEntry.getFailureReason())
                .failureDetails(logEntry.getFailureDetails())
                .consideredUsers(users)
                .skippedUsersCount(logEntry.getSkippedUsersCount())
                .initiatingSource(logEntry.getInitiatingSource())
                .initiatingActor(logEntry.getInitiatingActor())
                .build();
    }

    private Set<Program> resolvePrograms(List<UUID> ids) throws BadRequestException {
        Set<Program> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        if (programRepository == null) {
            throw new BadRequestException("Program repository is unavailable.");
        }
        for (UUID id : ids) {
            Program prog = programRepository.findById(id)
                    .filter(p -> !p.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Program not found with id: " + id));
            resolved.add(prog);
        }
        return resolved;
    }

    private Set<Course> resolveCourses(List<UUID> ids) throws BadRequestException {
        Set<Course> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        for (UUID id : ids) {
            resolved.add(courseRepository.findById(id)
                    .filter(c -> !c.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Course not found with id: " + id)));
        }
        return resolved;
    }

    private Set<LeadSource> resolveLeadSources(List<UUID> ids) throws BadRequestException {
        Set<LeadSource> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        for (UUID id : ids) {
            resolved.add(leadSourceRepository.findById(id)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Lead source not found with id: " + id)));
        }
        return resolved;
    }

    private Set<Grade> resolveGrades(List<UUID> ids) throws BadRequestException {
        Set<Grade> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        for (UUID id : ids) {
            resolved.add(gradeRepository.findById(id)
                    .filter(g -> !g.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Grade not found with id: " + id)));
        }
        return resolved;
    }

    private Set<CourseType> resolveCourseTypes(List<UUID> ids) throws BadRequestException {
        Set<CourseType> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        for (UUID id : ids) {
            resolved.add(courseTypeRepository.findById(id)
                    .filter(ct -> !ct.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Course type not found with id: " + id)));
        }
        return resolved;
    }

    private Set<Board> resolveBoards(List<UUID> ids) throws BadRequestException {
        Set<Board> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        if (boardRepository == null) {
            throw new BadRequestException("Specialization (Board) repository is unavailable.");
        }
        for (UUID id : ids) {
            resolved.add(boardRepository.findById(id)
                    .filter(b -> !b.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Specialization not found with id: " + id)));
        }
        return resolved;
    }

    private Set<Stream> resolveStreams(List<UUID> ids) throws BadRequestException {
        Set<Stream> resolved = new LinkedHashSet<>();
        if (ids == null || ids.isEmpty()) return resolved;
        for (UUID id : ids) {
            resolved.add(streamRepository.findById(id)
                    .filter(s -> !s.isDeleted())
                    .orElseThrow(() -> new BadRequestException("Stream not found with id: " + id)));
        }
        return resolved;
    }

    private void validateCanonicalConditionRelationships(
            Set<Program> programs,
            Set<Course> courses,
            Set<CourseType> courseTypes) throws BadRequestException {

        Set<UUID> selectedProgramIds = extractIds(programs, Program::getId);
        Set<UUID> selectedCourseTypeIds = extractIds(courseTypes, CourseType::getId);

        if (!courses.isEmpty() && !programs.isEmpty()) {
            Set<UUID> coveredProgramIds = new HashSet<>();
            for (Course c : courses) {
                Set<UUID> mappedProgs = resolveMappedProgramIdsForCourse(c);
                List<UUID> intersection = mappedProgs.stream().filter(selectedProgramIds::contains).toList();
                if (intersection.isEmpty()) {
                    throw new BadRequestException(
                            "Invalid condition combination: Course '" + c.getCourseName()
                                    + "' is not mapped to any of the selected Programs.");
                }
                coveredProgramIds.addAll(intersection);
            }
            for (Program p : programs) {
                if (!coveredProgramIds.contains(p.getId())) {
                    throw new BadRequestException(
                            "Invalid condition combination: Program '" + p.getName()
                                    + "' does not contain any of the selected Courses.");
                }
            }
        }

        if (!courses.isEmpty() && !courseTypes.isEmpty()) {
            Set<UUID> coveredTypeIds = new HashSet<>();
            for (Course c : courses) {
                UUID ctId = c.getCourseType() != null ? c.getCourseType().getId() : null;
                if (ctId == null || !selectedCourseTypeIds.contains(ctId)) {
                    String actualTypeName = c.getCourseType() != null ? c.getCourseType().getName() : "None";
                    throw new BadRequestException(
                            "Invalid condition combination: Course '" + c.getCourseName()
                                    + "' belongs to Course Type '" + actualTypeName
                                    + "', which is not among the selected Course Types.");
                }
                coveredTypeIds.add(ctId);
            }
            for (CourseType ct : courseTypes) {
                if (!coveredTypeIds.contains(ct.getId())) {
                    throw new BadRequestException(
                            "Invalid condition combination: Course Type '" + ct.getName()
                                    + "' has no matching Course among the selected Courses.");
                }
            }
        }

        if (courses.isEmpty() && !programs.isEmpty() && !courseTypes.isEmpty()) {
            Map<UUID, Set<UUID>> programToCourseTypes = new HashMap<>();
            for (Program p : programs) {
                Set<UUID> typesInProg = new HashSet<>();
                if (p.getCourses() != null) {
                    for (Course c : p.getCourses()) {
                        if (c != null && !c.isDeleted() && c.getCourseType() != null && c.getCourseType().getId() != null) {
                            typesInProg.add(c.getCourseType().getId());
                        }
                    }
                }
                programToCourseTypes.put(p.getId(), typesInProg);
            }
            List<Course> mappedCourses = courseRepository.findActiveCoursesByProgramIds(selectedProgramIds);
            if (mappedCourses != null) {
                for (Course c : mappedCourses) {
                    if (c == null || c.isDeleted() || c.getCourseType() == null || c.getCourseType().getId() == null) {
                        continue;
                    }
                    if (c.getPrograms() != null) {
                        for (Program p : c.getPrograms()) {
                            if (p != null && selectedProgramIds.contains(p.getId())) {
                                programToCourseTypes.computeIfAbsent(p.getId(), k -> new HashSet<>())
                                        .add(c.getCourseType().getId());
                            }
                        }
                    }
                }
            }

            boolean catalogPopulated = programToCourseTypes.values().stream().anyMatch(s -> !s.isEmpty())
                    || !loadAllActiveCourses().isEmpty();
            if (catalogPopulated) {
                Set<UUID> coveredTypes = new HashSet<>();
                for (Program p : programs) {
                    Set<UUID> types = programToCourseTypes.getOrDefault(p.getId(), Collections.emptySet());
                    List<UUID> matching = types.stream().filter(selectedCourseTypeIds::contains).toList();
                    if (matching.isEmpty()) {
                        throw new BadRequestException(
                                "Invalid condition combination: Program '" + p.getName()
                                        + "' has no courses belonging to the selected Course Types.");
                    }
                    coveredTypes.addAll(matching);
                }
                for (CourseType ct : courseTypes) {
                    if (!coveredTypes.contains(ct.getId())) {
                        throw new BadRequestException(
                                "Invalid condition combination: Course Type '" + ct.getName()
                                        + "' has no courses in any of the selected Programs.");
                    }
                }
            }
        }
    }

    private Set<UUID> resolveMappedProgramIdsForCourse(Course course) {
        Set<UUID> ids = new LinkedHashSet<>();
        if (course.getPrograms() != null) {
            for (Program p : course.getPrograms()) {
                if (p != null && !p.isDeleted() && p.getId() != null) {
                    ids.add(p.getId());
                }
            }
        }
        if (ids.isEmpty() && programRepository != null && course.getId() != null) {
            List<Program> mapped = programRepository.findActiveProgramsByCourseId(course.getId());
            if (mapped != null) {
                for (Program p : mapped) {
                    if (p != null && !p.isDeleted() && p.getId() != null) {
                        ids.add(p.getId());
                    }
                }
            }
        }
        return ids;
    }

    private List<Course> loadAllActiveCourses() {
        List<Course> activeCourses = courseRepository.findActiveCoursesWithProgramsAndType();
        if (activeCourses != null && !activeCourses.isEmpty()) {
            return activeCourses;
        }
        List<Course> all = courseRepository.findAllByIsDeletedFalse();
        if (all == null) {
            return Collections.emptyList();
        }
        return all.stream()
                .filter(c -> c != null && !c.isDeleted() && c.getStatus() == Status.ACTIVE)
                .sorted(Comparator.comparing(Course::getCourseName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    private Set<UUID> cleanIdSet(List<UUID> ids) {
        if (ids == null || ids.isEmpty()) return Collections.emptySet();
        return ids.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private <T> Set<UUID> extractIds(Collection<T> items, java.util.function.Function<T, UUID> idFn) {
        if (items == null || items.isEmpty()) return Collections.emptySet();
        Set<UUID> ids = new LinkedHashSet<>();
        for (T item : items) {
            if (item != null) {
                UUID id = idFn.apply(item);
                if (id != null) ids.add(id);
            }
        }
        return ids;
    }

    private <T> List<AllocationRuleResponse.ConditionOptionSummary> toConditionSummaries(
            Collection<T> items,
            java.util.function.Function<T, UUID> idFn,
            java.util.function.Function<T, String> nameFn,
            java.util.function.Function<T, String> codeFn) {
        if (items == null || items.isEmpty()) return Collections.emptyList();
        return items.stream()
                .filter(Objects::nonNull)
                .map(item -> AllocationRuleResponse.ConditionOptionSummary.builder()
                        .id(idFn.apply(item))
                        .name(nameFn.apply(item))
                        .code(codeFn.apply(item))
                        .build())
                .toList();
    }

    private UUID singleSummaryId(List<AllocationRuleResponse.ConditionOptionSummary> summaries) {
        return summaries != null && summaries.size() == 1 ? summaries.get(0).getId() : null;
    }

    private String joinSummaryNames(List<AllocationRuleResponse.ConditionOptionSummary> summaries) {
        if (summaries == null || summaries.isEmpty()) return null;
        return summaries.stream()
                .map(AllocationRuleResponse.ConditionOptionSummary::getName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(", "));
    }

    private List<UUID> extractSummaryIds(List<AllocationRuleResponse.ConditionOptionSummary> summaries) {
        if (summaries == null || summaries.isEmpty()) return Collections.emptyList();
        return summaries.stream().map(AllocationRuleResponse.ConditionOptionSummary::getId).toList();
    }

    private boolean isEligibleLeadReceiver(User user) {
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            return true;
        }
        for (Role r : user.getRoles()) {
            if (r == null || r.getName() == null) continue;
            String rn = r.getName().trim().toUpperCase(Locale.ROOT);
            if ("COUNSELOR".equals(rn) || "HOD".equals(rn) || "USER".equals(rn)) {
                return true;
            }
        }
        return false;
    }

    private String formatUserName(User user) {
        String first = user.getFirstName() != null ? user.getFirstName().trim() : "";
        String last = user.getLastName() != null ? user.getLastName().trim() : "";
        String full = (first + " " + last).trim();
        return !full.isEmpty() ? full : user.getUsername();
    }

    private String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null && !"anonymousUser".equals(auth.getName())) {
            return auth.getName();
        }
        return "SYSTEM";
    }

    private String csvCell(String val) {
        if (val == null) return "";
        String safe = val;
        if (!safe.isEmpty() && (safe.charAt(0) == '=' || safe.charAt(0) == '+' || safe.charAt(0) == '-' || safe.charAt(0) == '@')) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
