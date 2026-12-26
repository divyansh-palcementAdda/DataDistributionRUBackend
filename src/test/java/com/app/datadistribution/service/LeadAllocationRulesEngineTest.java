package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.dto.allocation.AllocationEvaluationResult;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.*;
import com.app.datadistribution.enums.*;
import com.app.datadistribution.event.LeadAllocatedEvent;
import com.app.datadistribution.integration.googleads.config.GoogleAdsIntegrationProperties;
import com.app.datadistribution.integration.googleads.dto.GoogleAdsWebhookRequest;
import com.app.datadistribution.integration.googleads.repository.GoogleAdsLeadEventRepository;
import com.app.datadistribution.integration.googleads.security.GoogleAdsWebhookValidator;
import com.app.datadistribution.integration.googleads.service.GoogleAdsLeadMapper;
import com.app.datadistribution.integration.googleads.service.impl.GoogleAdsWebhookServiceImpl;
import com.app.datadistribution.integration.meta.config.MetaProperties;
import com.app.datadistribution.integration.meta.dto.MetaLeadFieldDataDTO;
import com.app.datadistribution.integration.meta.dto.MetaLeadResponseDTO;
import com.app.datadistribution.integration.meta.entity.MetaWebhookEvent;
import com.app.datadistribution.integration.meta.entity.MetaWebhookEventStatus;
import com.app.datadistribution.integration.meta.repository.MetaWebhookEventRepository;
import com.app.datadistribution.integration.meta.service.MetaCampaignCourseResolver;
import com.app.datadistribution.integration.meta.service.impl.MetaLeadIngestionServiceImpl;
import com.app.datadistribution.integration.meta.service.interfaces.IMetaGraphApiService;
import com.app.datadistribution.integration.website.config.WebsiteIntegrationProperties;
import com.app.datadistribution.integration.website.dto.WebsiteLeadRequestDTO;
import com.app.datadistribution.integration.website.repository.WebsiteLeadSubmissionRepository;
import com.app.datadistribution.integration.website.service.impl.WebsiteLeadServiceImpl;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.*;
import com.app.datadistribution.service.dto.LeadAcademicResolutionResult;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.engine.LeadDistributionEngine;
import com.app.datadistribution.service.impl.*;
import com.app.datadistribution.service.interfaces.*;
import com.app.datadistribution.service.util.LeadAcademicResolver;
import com.app.datadistribution.service.util.ProgramCourseResolver;

import jakarta.persistence.EntityManager;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

@ExtendWith(MockitoExtension.class)
class LeadAllocationRulesEngineTest {

    @Mock private LeadAllocationRuleRepository ruleRepository;
    @Mock private LeadAllocationRoundRobinStateRepository roundRobinStateRepository;
    @Mock private LeadAllocationAttemptLogRepository attemptLogRepository;
    @Mock private LeadRepository leadRepository;
    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private LeadStatusRepository leadStatusRepository;
    @Mock private LeadFollowUpRepository leadFollowUpRepository;
    @Mock private LeadAssignmentHistoryRepository leadAssignmentHistoryRepository;
    @Mock private CrmSettingRepository crmSettingRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    // Multi-source dependencies
    @Mock private LeadSourceRepository leadSourceRepository;
    @Mock private BoardRepository boardRepository;
    @Mock private StreamRepository streamRepository;
    @Mock private GradeRepository gradeRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private CourseTypeRepository courseTypeRepository;
    @Mock private LeadStatusHistoryRepository leadStatusHistoryRepository;
    @Mock private LeadFeedbackRepository leadFeedbackRepository;
    @Mock private LeadAvailedRepository leadAvailedRepository;
    @Mock private ProgramCourseResolver programCourseResolver;
    @Mock private LeadAcademicResolver leadAcademicResolver;
    @Mock private IUserDataScopeService userDataScopeService;
    @Mock private ILeadStatusTransitionService leadStatusTransitionService;
    @Mock private com.app.datadistribution.integration.cms.service.IStudentVerificationService studentVerificationService;
    @Mock private ILocationService locationService;
    @Mock private LeadMapper leadMapper;
    @Mock private EntityManager entityManager;

    @Mock private MetaProperties metaProperties;
    @Mock private MetaWebhookEventRepository metaEventRepository;
    @Mock private IMetaGraphApiService metaGraphApiService;
    @Mock private MetaCampaignCourseResolver metaCampaignCourseResolver;
    @Mock private WebsiteLeadSubmissionRepository websiteSubmissionRepository;
    @Mock private WebsiteIntegrationProperties websiteProperties;
    @Mock private GoogleAdsIntegrationProperties googleAdsProperties;
    @Mock private GoogleAdsLeadEventRepository googleAdsEventRepository;

    private LeadAllocationRuleEngineServiceImpl engine;
    private LeadDataScopeServiceImpl leadDataScopeService;
    private LeadDeduplicationServiceImpl deduplicationService;
    private LeadServiceImpl leadService;

    private User userX, userY, user1, user2, user3, inactiveUser, systemUser, adminUser;
    private Department deptA, deptB;
    private Course courseXyz, courseAbc;
    private LeadSource metaSource, webSource, gadsSource, manualSource;
    private Grade grade12;
    private CourseType ugType;
    private Stream scienceStream;
    private LeadStatus rawStatus;

    private Map<UUID, Long> rawCountByUser;
    private Map<UUID, Long> followUpCountByUser;
    private AtomicReference<LeadAllocationRoundRobinState> rrStateDeptA;
    private List<LeadAllocationAttemptLog> savedLogs;
    private List<LeadAssignmentHistory> savedHistories;

    @BeforeEach
    void setUp() throws Exception {
        engine = new LeadAllocationRuleEngineServiceImpl(
                ruleRepository, roundRobinStateRepository, attemptLogRepository,
                leadRepository, userRepository, departmentRepository,
                leadStatusRepository, leadFollowUpRepository, leadAssignmentHistoryRepository,
                eventPublisher);
        engine.setCrmSettingRepository(crmSettingRepository);
        LocalDateTime now = LocalDateTime.of(2026, 12, 22, 11, 0, 0);
        engine.setClock(Clock.fixed(ZonedDateTime.of(now, ZoneId.of("Asia/Kolkata")).toInstant(), ZoneId.of("Asia/Kolkata")));

        rawCountByUser = new ConcurrentHashMap<>();
        followUpCountByUser = new ConcurrentHashMap<>();
        rrStateDeptA = new AtomicReference<>();
        savedLogs = new CopyOnWriteArrayList<>();
        savedHistories = new CopyOnWriteArrayList<>();

        deptA = Department.builder().name("Department A").code("DEPT_A").active(true).build();
        deptA.setId(UUID.randomUUID());
        deptB = Department.builder().name("Department B").code("DEPT_B").active(true).build();
        deptB.setId(UUID.randomUUID());

        Role counselorRole = Role.builder().name(RoleType.COUNSELOR.name()).build();
        Role superAdminRole = Role.builder().name(RoleType.SUPER_ADMIN.name()).build();
        Role adminRole = Role.builder().name(RoleType.ADMIN.name()).build();

        userX = buildUser("userx", "User", "X", true, deptA, counselorRole, now.minusDays(10));
        userY = buildUser("usery", "User", "Y", true, deptB, counselorRole, now.minusDays(9));
        user1 = buildUser("user1", "User", "One", true, deptA, counselorRole, now.minusDays(8));
        user2 = buildUser("user2", "User", "Two", true, deptA, counselorRole, now.minusDays(7));
        user3 = buildUser("user3", "User", "Three", true, deptA, counselorRole, now.minusDays(6));
        inactiveUser = buildUser("inactive", "Inactive", "User", false, deptA, counselorRole, now.minusDays(5));
        systemUser = buildUser("superadmin", "System", "Admin", true, null, superAdminRole, now.minusDays(30));
        adminUser = buildUser("admin1", "Admin", "One", true, null, adminRole, now.minusDays(20));

        courseXyz = Course.builder().courseName("Course XYZ").courseCode("XYZ").build();
        courseXyz.setId(UUID.randomUUID());
        courseAbc = Course.builder().courseName("Course ABC").courseCode("ABC").build();
        courseAbc.setId(UUID.randomUUID());

        metaSource = LeadSource.builder().name("Meta Ads").code("META_ADS").active(true).build();
        metaSource.setId(UUID.randomUUID());
        webSource = LeadSource.builder().name("Website").code("WEBSITE").active(true).build();
        webSource.setId(UUID.randomUUID());
        gadsSource = LeadSource.builder().name("Google Ads").code("GOOGLE_ADS").active(true).build();
        gadsSource.setId(UUID.randomUUID());
        manualSource = LeadSource.builder().name("Walk-In").code("WALKIN").active(true).build();
        manualSource.setId(UUID.randomUUID());

        grade12 = Grade.builder().name("12").active(true).build();
        grade12.setId(UUID.randomUUID());
        ugType = CourseType.builder().name("UG").status(Status.ACTIVE).build();
        ugType.setId(UUID.randomUUID());
        scienceStream = Stream.builder().name("Science").active(true).build();
        scienceStream.setId(UUID.randomUUID());

        rawStatus = LeadStatus.builder().name("Raw").code("RAW").active(true).sentimentCategory(SentimentCategory.NEUTRAL).build();
        rawStatus.setId(UUID.randomUUID());

        lenient().when(crmSettingRepository.findBySettingKeyAndIsDeletedFalse(LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED))
                .thenReturn(Optional.of(CrmSetting.builder()
                        .settingKey(LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
                        .settingValue("true").build()));
        lenient().when(leadStatusRepository.findByCodeIgnoreCase("RAW")).thenReturn(Optional.of(rawStatus));
        lenient().when(leadStatusRepository.findById(rawStatus.getId())).thenReturn(Optional.of(rawStatus));
        lenient().when(courseRepository.findById(courseXyz.getId())).thenReturn(Optional.of(courseXyz));
        lenient().when(courseRepository.findById(courseAbc.getId())).thenReturn(Optional.of(courseAbc));
        lenient().when(departmentRepository.findById(deptA.getId())).thenReturn(Optional.of(deptA));
        lenient().when(departmentRepository.findById(deptB.getId())).thenReturn(Optional.of(deptB));

        for (User u : List.of(userX, userY, user1, user2, user3, inactiveUser)) {
            lenient().when(userRepository.findByIdForUpdate(u.getId())).thenReturn(Optional.of(u));
            lenient().when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }

        lenient().when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            return l;
        });
        lenient().when(leadAssignmentHistoryRepository.save(any(LeadAssignmentHistory.class))).thenAnswer(inv -> {
            LeadAssignmentHistory h = inv.getArgument(0);
            if (h.getId() == null) h.setId(UUID.randomUUID());
            savedHistories.add(h);
            return h;
        });
        lenient().when(leadStatusHistoryRepository.save(any(LeadStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(attemptLogRepository.save(any(LeadAllocationAttemptLog.class))).thenAnswer(inv -> {
            LeadAllocationAttemptLog l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            savedLogs.add(l);
            return l;
        });

        lenient().when(leadFollowUpRepository.countActiveTodayFollowUpsGroupedByUserIds(anyCollection(), any(), any()))
                .thenAnswer(inv -> {
                    @SuppressWarnings("unchecked")
                    Collection<UUID> ids = inv.getArgument(0);
                    List<Object[]> rows = new ArrayList<>();
                    for (UUID id : ids) {
                        rows.add(new Object[]{id, followUpCountByUser.getOrDefault(id, 0L)});
                    }
                    return rows;
                });
        lenient().when(leadRepository.countCurrentRawLeadsGroupedByUserIds(anyCollection(), eq(rawStatus.getId())))
                .thenAnswer(inv -> {
                    @SuppressWarnings("unchecked")
                    Collection<UUID> ids = inv.getArgument(0);
                    List<Object[]> rows = new ArrayList<>();
                    for (UUID id : ids) {
                        rows.add(new Object[]{id, rawCountByUser.getOrDefault(id, 0L)});
                    }
                    return rows;
                });

        lenient().when(roundRobinStateRepository.findByDepartmentIdForUpdate(deptA.getId()))
                .thenAnswer(inv -> Optional.ofNullable(rrStateDeptA.get()));
        lenient().when(roundRobinStateRepository.findByDepartmentIdAndIsDeletedFalse(deptA.getId()))
                .thenAnswer(inv -> Optional.ofNullable(rrStateDeptA.get()));
        lenient().when(roundRobinStateRepository.save(any(LeadAllocationRoundRobinState.class))).thenAnswer(inv -> {
            LeadAllocationRoundRobinState s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            if (s.getDepartment() != null && deptA.getId().equals(s.getDepartment().getId())) {
                rrStateDeptA.set(s);
            }
            return s;
        });

        leadDataScopeService = new LeadDataScopeServiceImpl(userDataScopeService);
        deduplicationService = new LeadDeduplicationServiceImpl(leadRepository, leadStatusHistoryRepository);
        leadService = new LeadServiceImpl(
                leadRepository, leadSourceRepository, leadStatusRepository,
                boardRepository, streamRepository, gradeRepository, departmentRepository,
                userRepository, leadStatusHistoryRepository, leadFeedbackRepository,
                leadAvailedRepository, leadAssignmentHistoryRepository, courseRepository,
                programRepository, programCourseResolver, leadAcademicResolver,
                userDataScopeService, leadDataScopeService, leadStatusTransitionService,
                studentVerificationService, locationService, leadMapper, entityManager
        );
        leadService.setLeadDeduplicationService(deduplicationService);
        leadService.setLeadAllocationRuleEngineService(engine);
        var publisherField = LeadServiceImpl.class.getDeclaredField("eventPublisher");
        publisherField.setAccessible(true);
        publisherField.set(leadService, eventPublisher);

        lenient().when(leadMapper.toEntity(any(LeadRequest.class))).thenAnswer(inv -> {
            LeadRequest r = inv.getArgument(0);
            return Lead.builder()
                    .fullName(r.getFullName())
                    .phoneNumber(r.getPhoneNumber())
                    .email(r.getEmail())
                    .statusHistories(new ArrayList<>())
                    .assignmentHistories(new ArrayList<>())
                    .build();
        });
        lenient().when(leadMapper.toDto(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            com.app.datadistribution.dto.user.UserSummaryResponse assignedDto = l.getAssignedTo() != null
                    ? com.app.datadistribution.dto.user.UserSummaryResponse.builder()
                            .id(l.getAssignedTo().getId())
                            .username(l.getAssignedTo().getUsername())
                            .build()
                    : null;
            return LeadResponse.builder()
                    .id(l.getId())
                    .leadCode(l.getLeadCode())
                    .fullName(l.getFullName())
                    .phoneNumber(l.getPhoneNumber())
                    .assignedTo(assignedDto)
                    .build();
        });
        lenient().when(leadAcademicResolver.resolveLeadAcademicMappingsForUpload(
                any(), any(), any(), any(), any(), any(), any(), anyInt()))
                .thenReturn(LeadAcademicResolutionResult.builder()
                        .programs(new HashSet<>())
                        .interestedCourses(new HashSet<>())
                        .build());
        lenient().when(leadAcademicResolver.resolveLeadAcademicMappings(any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    UUID cid = inv.getArgument(1);
                    UUID ctid = inv.getArgument(3);
                    Course c = cid != null && cid.equals(courseXyz.getId()) ? courseXyz : (cid != null && cid.equals(courseAbc.getId()) ? courseAbc : null);
                    CourseType ct = ctid != null && ctid.equals(ugType.getId()) ? ugType : null;
                    return LeadAcademicResolutionResult.builder()
                            .course(c)
                            .courseType(ct)
                            .programs(new HashSet<>())
                            .interestedCourses(c != null ? new HashSet<>(Set.of(c)) : new HashSet<>())
                            .build();
                });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private User buildUser(String username, String fn, String ln, boolean active, Department dept, Role role, LocalDateTime createdAt) {
        User u = User.builder()
                .username(username).firstName(fn).lastName(ln).email(username + "@ru.ac.in")
                .active(active).locked(false)
                .departments(dept != null ? new HashSet<>(Set.of(dept)) : new HashSet<>())
                .roles(role != null ? new HashSet<>(Set.of(role)) : new HashSet<>())
                .build();
        u.setId(UUID.randomUUID());
        u.setCreatedAt(createdAt);
        return u;
    }

    private Lead buildLead(Course course, LeadSource source, Grade grade, CourseType courseType, Stream stream) {
        Lead l = Lead.builder()
                .leadCode("LEAD-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .fullName("Test Lead")
                .phoneNumber("9999988888")
                .currentStatus(rawStatus)
                .course(course)
                .interestedCourses(course != null ? new HashSet<>(Set.of(course)) : new HashSet<>())
                .leadSources(source != null ? new HashSet<>(Set.of(source)) : new HashSet<>())
                .grade(grade)
                .courseType(courseType)
                .stream(stream)
                .statusHistories(new ArrayList<>())
                .assignmentHistories(new ArrayList<>())
                .active(true)
                .build();
        l.setId(UUID.randomUUID());
        return l;
    }

    private LeadAllocationRule ruleForUser(String name, int priority, User target,
                                           Course course, LeadSource source, Grade grade, CourseType ct, Stream stream) {
        LeadAllocationRule r = LeadAllocationRule.builder()
                .ruleName(name).enabled(true).priority(priority)
                .targetType(AllocationTargetType.USER).targetUser(target)
                .course(course).leadSource(source).grade(grade).courseType(ct).stream(stream)
                .build();
        r.setId(UUID.randomUUID());
        return r;
    }

    private LeadAllocationRule ruleForDept(String name, int priority, Department dept,
                                           Course course, LeadSource source, Grade grade, CourseType ct, Stream stream) {
        LeadAllocationRule r = LeadAllocationRule.builder()
                .ruleName(name).enabled(true).priority(priority)
                .targetType(AllocationTargetType.DEPARTMENT).targetDepartment(dept)
                .course(course).leadSource(source).grade(grade).courseType(ct).stream(stream)
                .build();
        r.setId(UUID.randomUUID());
        return r;
    }

    @Test
    @DisplayName("User Target Rules: Course XYZ -> User X, Source META -> User Y, Inactive / RAW=40 / FollowUp=30 blocks allocation without fallback")
    void testUserTargetRulesAndDailyLimitEnforcement() {
        LeadAllocationRule courseRule = ruleForUser("Course XYZ -> User X", 1, userX, courseXyz, null, null, null, null);
        LeadAllocationRule metaRule = ruleForUser("Source META -> User Y", 2, userY, null, metaSource, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(courseRule, metaRule));

        // 1. Course XYZ routes directly to User X
        Lead l1 = buildLead(courseXyz, manualSource, null, null, null);
        AllocationEvaluationResult r1 = engine.evaluateAndAllocate(l1, systemUser, "MANUAL");
        assertTrue(r1.isAllocated());
        assertEquals(userX.getId(), l1.getAssignedTo().getId());
        assertEquals(AllocationAttemptStatus.ALLOCATED, r1.getStatus());

        // 2. Source META (other course) routes to User Y
        Lead l2 = buildLead(courseAbc, metaSource, null, null, null);
        AllocationEvaluationResult r2 = engine.evaluateAndAllocate(l2, systemUser, "META_ADS");
        assertTrue(r2.isAllocated());
        assertEquals(userY.getId(), l2.getAssignedTo().getId());

        // 3. Inactive target user -> unallocated with USER_INACTIVE
        LeadAllocationRule inactiveRule = ruleForUser("Inactive Target", 1, inactiveUser, courseXyz, null, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(inactiveRule, metaRule));
        Lead l3 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r3 = engine.evaluateAndAllocate(l3, systemUser, "META_ADS");
        assertFalse(r3.isAllocated());
        assertNull(l3.getAssignedTo(), "Must NOT silently fall back to User Y");
        assertEquals(AllocationAttemptStatus.UNALLOCATED, r3.getStatus());
        assertEquals(AllocationFailureReason.USER_INACTIVE, r3.getFailureReason());

        // 4. User X hits canonical RAW limit (40) -> unallocated, RAW_DAILY_LIMIT_REACHED
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(courseRule, metaRule));
        rawCountByUser.put(userX.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS);
        Lead l4 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r4 = engine.evaluateAndAllocate(l4, systemUser, "META_ADS");
        assertFalse(r4.isAllocated());
        assertNull(l4.getAssignedTo());
        assertEquals(AllocationFailureReason.RAW_DAILY_LIMIT_REACHED, r4.getFailureReason());

        // 5. User X hits canonical FOLLOW-UP daily limit (30) -> unallocated, FOLLOWUP_DAILY_LIMIT_REACHED
        rawCountByUser.put(userX.getId(), 5L);
        followUpCountByUser.put(userX.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS);
        Lead l5 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r5 = engine.evaluateAndAllocate(l5, systemUser, "META_ADS");
        assertFalse(r5.isAllocated());
        assertNull(l5.getAssignedTo());
        assertEquals(AllocationFailureReason.FOLLOWUP_DAILY_LIMIT_REACHED, r5.getFailureReason());
        assertFalse(savedLogs.isEmpty());
    }

    @Test
    @DisplayName("Department Round Robin: skips RAW=40 and FollowUp=30 users, assigns User3, persists RR state, and stops when all skipped")
    void testDepartmentRoundRobinSkippingLimitsAndExhaustion() {
        when(userRepository.findActiveUsersByDepartmentId(deptA.getId()))
                .thenReturn(List.of(user1, user2, user3));
        LeadAllocationRule deptRule = ruleForDept("Course XYZ -> Dept A", 1, deptA, courseXyz, null, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(deptRule));

        // 1st lead: all eligible -> User1 selected
        Lead l1 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r1 = engine.evaluateAndAllocate(l1, systemUser, "META_ADS");
        assertTrue(r1.isAllocated());
        assertEquals(user1.getId(), l1.getAssignedTo().getId());

        // Next RR starts at User2: mark User2 at Follow-up limit (30) and User3 at RAW limit (40) -> wraps to User1?
        // Actually test User1 & User2 both over limits when RR starts from lastAssigned=null or User3:
        rrStateDeptA.set(LeadAllocationRoundRobinState.builder().department(deptA).lastAssignedUser(user3).build());
        rawCountByUser.put(user1.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS); // User1 skipped: RAW 40
        followUpCountByUser.put(user2.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS); // User2 skipped: FU 30

        Lead l2 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r2 = engine.evaluateAndAllocate(l2, systemUser, "META_ADS");
        assertTrue(r2.isAllocated());
        assertEquals(user3.getId(), l2.getAssignedTo().getId());
        assertEquals(3, r2.getConsideredUsers().size());
        assertEquals(AllocationFailureReason.RAW_DAILY_LIMIT_REACHED.name(), r2.getConsideredUsers().get(0).getSkipReason());
        assertEquals(AllocationFailureReason.FOLLOWUP_DAILY_LIMIT_REACHED.name(), r2.getConsideredUsers().get(1).getSkipReason());
        assertEquals("ALLOCATED", r2.getConsideredUsers().get(2).getOutcome());
        assertEquals(user3.getId(), rrStateDeptA.get().getLastAssignedUser().getId());

        // Subsequent lead continues Round Robin from User3 -> User1 when User1 becomes eligible again
        rawCountByUser.put(user1.getId(), 10L);
        Lead l3 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r3 = engine.evaluateAndAllocate(l3, systemUser, "META_ADS");
        assertTrue(r3.isAllocated());
        assertEquals(user1.getId(), l3.getAssignedTo().getId());

        // All users in Dept A over limit -> stays unallocated, NO outside user (userY) assigned!
        rawCountByUser.put(user1.getId(), 40L);
        rawCountByUser.put(user3.getId(), 40L);
        Lead l4 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r4 = engine.evaluateAndAllocate(l4, systemUser, "META_ADS");
        assertFalse(r4.isAllocated());
        assertNull(l4.getAssignedTo());
        assertEquals(AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED, r4.getFailureReason());
        assertEquals(3, r4.getAttemptLog().getSkippedUsersCount());
    }

    @Test
    @DisplayName("Matching Conditions, Priority Ordering, No Match, and Equal-Priority Conflict Detection")
    void testConditionsPrioritiesNoMatchAndConflicts() {
        Lead fullLead = buildLead(courseXyz, metaSource, grade12, ugType, scienceStream);
        Lead unmatchedLead = buildLead(courseAbc, webSource, null, null, null);

        // Single conditions + combinations
        List<LeadAllocationRule> individualRules = List.of(
                ruleForUser("Course only", 1, userX, courseXyz, null, null, null, null),
                ruleForUser("Source only", 1, userX, null, metaSource, null, null, null),
                ruleForUser("Grade only", 1, userX, null, null, grade12, null, null),
                ruleForUser("CourseType only", 1, userX, null, null, null, ugType, null),
                ruleForUser("Stream only", 1, userX, null, null, null, null, scienceStream),
                ruleForUser("Course+Source", 1, userX, courseXyz, metaSource, null, null, null),
                ruleForUser("Course+Grade+Stream", 1, userX, courseXyz, null, grade12, null, scienceStream),
                ruleForUser("All 5 Combined", 1, userX, courseXyz, metaSource, grade12, ugType, scienceStream)
        );
        for (LeadAllocationRule r : individualRules) {
            when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                    .thenReturn(List.of(r));
            Lead testLead = buildLead(courseXyz, metaSource, grade12, ugType, scienceStream);
            assertTrue(engine.evaluateAndAllocate(testLead, systemUser, "MANUAL").isAllocated(), "Expected match for " + r.getRuleName());

            Lead noMatch = buildLead(courseAbc, webSource, null, null, null);
            AllocationEvaluationResult noMatchRes = engine.evaluateAndAllocate(noMatch, systemUser, "MANUAL");
            assertFalse(noMatchRes.isAllocated(), "Should NOT match " + r.getRuleName());
            assertEquals(AllocationAttemptStatus.NO_MATCHING_RULE, noMatchRes.getStatus());
        }

        // Priority ordering: Priority 1 beats Priority 2 and 3
        LeadAllocationRule p1 = ruleForUser("Priority 1", 1, userX, courseXyz, null, null, null, null);
        LeadAllocationRule p2 = ruleForDept("Priority 2", 2, deptA, null, metaSource, null, null, null);
        LeadAllocationRule p3 = ruleForUser("Priority 3", 3, userY, courseXyz, null, grade12, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(p1, p2, p3));
        AllocationEvaluationResult priRes = engine.evaluateAndAllocate(fullLead, systemUser, "META_ADS");
        assertTrue(priRes.isAllocated());
        assertEquals(p1.getId(), priRes.getMatchedRule().getId());
        assertEquals(userX.getId(), fullLead.getAssignedTo().getId());

        // Conflicting equal priority + equal specificity -> RULE_CONFLICT, unallocated
        LeadAllocationRule c1 = ruleForUser("Conflict 1", 1, userX, courseXyz, null, null, null, null);
        LeadAllocationRule c2 = ruleForUser("Conflict 2", 1, userY, null, metaSource, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(c1, c2));
        Lead conflictLead = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult conflictRes = engine.evaluateAndAllocate(conflictLead, systemUser, "META_ADS");
        assertFalse(conflictRes.isAllocated());
        assertNull(conflictLead.getAssignedTo());
        assertEquals(AllocationAttemptStatus.RULE_CONFLICT, conflictRes.getStatus());
        assertEquals(AllocationFailureReason.EQUAL_PRIORITY_RULE_CONFLICT, conflictRes.getFailureReason());
        assertEquals(AllocationAttemptStatus.NO_MATCHING_RULE, engine.evaluateAndAllocate(unmatchedLead, systemUser, "WEBSITE").getStatus());
    }

    @Test
    @DisplayName("Multi-Source Regression: Manual, Meta (+ duplicate retry), Website, Google Ads, Bulk Upload integrate cleanly")
    void testMultiSourceIntegrationAndIdempotency() throws Exception {
        LeadAllocationRule metaCourseRule = ruleForUser("Course XYZ Meta -> User X", 1, userX, courseXyz, null, null, null, null);
        LeadAllocationRule fallbackRule = ruleForUser("Web/GAds/Bulk -> User Y", 2, userY, null, null, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(metaCourseRule, fallbackRule));

        when(leadSourceRepository.findById(metaSource.getId())).thenReturn(Optional.of(metaSource));
        when(leadSourceRepository.findById(webSource.getId())).thenReturn(Optional.of(webSource));
        when(leadSourceRepository.findById(gadsSource.getId())).thenReturn(Optional.of(gadsSource));
        when(leadSourceRepository.findById(manualSource.getId())).thenReturn(Optional.of(manualSource));

        // 1. Manual creation (Admin without explicit assignee -> routes via rule)
        SecurityContext ctx = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);
        lenient().when(auth.isAuthenticated()).thenReturn(true);
        lenient().when(auth.getName()).thenReturn("admin1");
        lenient().when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);
        lenient().when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(adminUser));
        lenient().when(userDataScopeService.getScopeForCurrentUser()).thenReturn(
                UserDataScope.builder().scopeType(UserDataScope.ScopeType.SYSTEM).userId(adminUser.getId()).isAdmin(true).build());
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(Collections.emptyList());

        LeadResponse manualRes = leadService.create(LeadRequest.builder()
                .fullName("Manual Student").phoneNumber("9111111111")
                .courseId(courseXyz.getId()).leadSourceIds(List.of(manualSource.getId())).build());
        assertNotNull(manualRes.getAssignedTo());
        assertEquals(userX.getId(), manualRes.getAssignedTo().getId());

        // 2. Meta ingestion -> creates & routes to User X; duplicate webhook matches & does NOT reallocate
        SecurityContextHolder.clearContext();
        when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(systemUser));
        when(metaProperties.getSystemUsername()).thenReturn("superadmin");
        when(leadSourceRepository.findByCodeIgnoreCase("META_ADS")).thenReturn(Optional.of(metaSource));
        when(metaCampaignCourseResolver.resolve(any(), any())).thenReturn(
                MetaCampaignCourseResolver.MetaCourseResolutionResult.builder()
                        .status(MetaCampaignCourseResolver.MetaCourseResolutionResult.Status.SUCCESS)
                        .course(courseXyz)
                        .mappingMethod(MetaCampaignCourseResolver.MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER)
                        .confidence(MetaCampaignCourseResolver.MetaCourseResolutionResult.Confidence.HIGH)
                        .mappingReason("Matched")
                        .campaignCandidates(List.of())
                        .adCandidates(List.of())
                        .build());
        when(metaGraphApiService.retrieveLead("lg_rule_1")).thenReturn(MetaLeadResponseDTO.builder()
                .id("lg_rule_1").fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Meta Student")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("9222222222")),
                        new MetaLeadFieldDataDTO("email", List.of("meta@example.com"))
                )).build());

        MetaLeadIngestionServiceImpl metaIngestion = new MetaLeadIngestionServiceImpl(
                metaProperties, metaEventRepository, metaGraphApiService, leadService,
                leadSourceRepository, courseRepository, programRepository, userRepository,
                metaCampaignCourseResolver, deduplicationService, leadMapper);
        MetaWebhookEvent metaEvent = MetaWebhookEvent.builder()
                .leadgenId("lg_rule_1").status(MetaWebhookEventStatus.PENDING).maxRetries(3).build();
        metaIngestion.processEvent(metaEvent);
        assertNotNull(metaEvent.getLeadId());
        verify(leadAssignmentHistoryRepository, atLeast(2)).save(any());

        // Duplicate webhook matched existing allocated lead -> evaluateAndAllocate NOT invoked again, history unchanged
        int historyCountBeforeDup = savedHistories.size();
        Lead alreadyAllocated = buildLead(courseXyz, metaSource, null, null, null);
        alreadyAllocated.setFullName("Meta Student");
        alreadyAllocated.setPhoneNumber("9222222222");
        alreadyAllocated.setEmail("meta@example.com");
        alreadyAllocated.setAssignedTo(userX);
        when(metaGraphApiService.retrieveLead("lg_rule_1_dup")).thenReturn(MetaLeadResponseDTO.builder()
                .id("lg_rule_1_dup").fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Meta Student")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("9222222222")),
                        new MetaLeadFieldDataDTO("email", List.of("meta@example.com"))
                )).build());
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(alreadyAllocated));
        metaIngestion.processEvent(MetaWebhookEvent.builder()
                .leadgenId("lg_rule_1_dup").status(MetaWebhookEventStatus.PENDING).maxRetries(3).build());
        assertEquals(historyCountBeforeDup, savedHistories.size(), "Webhook duplicate/retry must NOT re-allocate");
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(Collections.emptyList());

        // 3. Website ingestion -> routes via rule
        when(leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse("WEBSITE_FEES_INQUIRY")).thenReturn(Optional.of(webSource));
        when(websiteProperties.getSystemUsername()).thenReturn("superadmin");
        WebsiteLeadServiceImpl webService = new WebsiteLeadServiceImpl(
                leadService, leadSourceRepository, courseRepository, programRepository, userRepository,
                websiteSubmissionRepository, websiteProperties, deduplicationService);
        WebsiteLeadRequestDTO webReq = new WebsiteLeadRequestDTO();
        webReq.setSourceCode("WEBSITE_FEES_INQUIRY");
        webReq.setName("Web Student");
        webReq.setMobile("9333333333");
        webService.ingestLead(webReq, "127.0.0.1");
        assertTrue(savedHistories.stream().anyMatch(h -> userY.getId().equals(h.getNewAssignedUser().getId())));

        // 4. Google Ads ingestion -> routes via rule
        GoogleAdsWebhookValidator gValidator = mock(GoogleAdsWebhookValidator.class);
        when(leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse("GOOGLE_ADS")).thenReturn(Optional.of(gadsSource));
        when(googleAdsProperties.getSystemUsername()).thenReturn("superadmin");
        GoogleAdsWebhookServiceImpl gadsService = new GoogleAdsWebhookServiceImpl(
                googleAdsProperties, gValidator, googleAdsEventRepository, new GoogleAdsLeadMapper(),
                leadService, deduplicationService, leadSourceRepository, courseRepository, programRepository, userRepository);
        gadsService.processWebhook(GoogleAdsWebhookRequest.builder()
                .leadId("gads_rule_1").googleKey("k").isTest(false)
                .userColumnData(List.of(
                        new GoogleAdsWebhookRequest.UserColumnData("FULL_NAME", "GAds Student", null),
                        new GoogleAdsWebhookRequest.UserColumnData("PHONE_NUMBER", "9444444444", null)
                )).build(), "{}");
        assertEquals(4, savedHistories.size());

        // 5. Bulk Upload -> unassigned row invokes rule engine
        SecurityContextHolder.setContext(ctx);
        LeadBulkUploadServiceImpl bulkService = new LeadBulkUploadServiceImpl(
                leadRepository, leadSourceRepository, leadStatusRepository, boardRepository, streamRepository,
                gradeRepository, departmentRepository, userRepository, courseTypeRepository, courseRepository,
                programRepository, programCourseResolver, leadAcademicResolver, leadStatusHistoryRepository,
                leadDataScopeService, deduplicationService);
        bulkService.setLeadAllocationRuleEngineService(engine);

        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet s = wb.createSheet("Leads");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Full Name");
            h.createCell(1).setCellValue("Phone Number");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("Bulk Student");
            r.createCell(1).setCellValue("9555555555");
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            wb.write(bos);
            excelBytes = bos.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "leads.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", excelBytes);
        bulkService.bulkUploadLeads(file, null, null, null, null, null, webSource.getId(), null, rawStatus.getId(), null, null);
        assertEquals(5, savedHistories.size(), "Bulk upload row should be auto-allocated by rules engine");
    }

    @Test
    @DisplayName("Concurrency: simultaneous Round Robin allocations across 6 leads distribute evenly without duplicate or lost state")
    void testConcurrentDepartmentRoundRobin() throws Exception {
        when(userRepository.findActiveUsersByDepartmentId(deptA.getId()))
                .thenReturn(List.of(user1, user2, user3));
        LeadAllocationRule deptRule = ruleForDept("Concurrent Dept A", 1, deptA, courseXyz, null, null, null, null);
        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(deptRule));

        int totalLeads = 6;
        List<Lead> leads = new ArrayList<>();
        for (int i = 0; i < totalLeads; i++) {
            leads.add(buildLead(courseXyz, metaSource, null, null, null));
        }

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(totalLeads);
        AtomicInteger allocatedCounter = new AtomicInteger(0);
        Map<UUID, AtomicInteger> perUserCount = new ConcurrentHashMap<>();

        for (Lead lead : leads) {
            pool.submit(() -> {
                try {
                    ready.await();
                    AllocationEvaluationResult res = engine.evaluateAndAllocate(lead, systemUser, "META_ADS");
                    if (res.isAllocated() && res.getAssignedUser() != null) {
                        allocatedCounter.incrementAndGet();
                        perUserCount.computeIfAbsent(res.getAssignedUser().getId(), k -> new AtomicInteger(0)).incrementAndGet();
                    }
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }

        ready.countDown();
        assertTrue(done.await(10, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(totalLeads, allocatedCounter.get());
        assertEquals(2, perUserCount.get(user1.getId()).get());
        assertEquals(2, perUserCount.get(user2.getId()).get());
        assertEquals(2, perUserCount.get(user3.getId()).get());
        verify(eventPublisher, times(totalLeads)).publishEvent(any(LeadAllocatedEvent.class));
    }

    @Test
    @DisplayName("Multi-User Cross-Department Rule: rotates Round Robin across selected users from Dept A & Dept B, skips over-limit users, and sets user's department")
    void testMultiUserAcrossDifferentDepartmentsRule() {
        UUID ruleId = UUID.randomUUID();
        AtomicReference<LeadAllocationRoundRobinState> ruleRrState = new AtomicReference<>();
        when(roundRobinStateRepository.findByRuleIdForUpdate(ruleId))
                .thenAnswer(inv -> Optional.ofNullable(ruleRrState.get()));
        when(roundRobinStateRepository.findByRuleIdAndIsDeletedFalse(ruleId))
                .thenAnswer(inv -> Optional.ofNullable(ruleRrState.get()));
        when(roundRobinStateRepository.save(any(LeadAllocationRoundRobinState.class))).thenAnswer(inv -> {
            LeadAllocationRoundRobinState s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            if (ruleId.equals(s.getRuleId())) ruleRrState.set(s);
            return s;
        });

        LeadAllocationRule multiUserRule = LeadAllocationRule.builder()
                .ruleName("Multi-User Cross-Dept")
                .enabled(true)
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUsers(new LinkedHashSet<>(List.of(userX, userY))) // userX in deptA, userY in deptB
                .course(courseXyz)
                .build();
        multiUserRule.setId(ruleId);

        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(multiUserRule));

        // Lead 1 -> userX (oldest createdAt), department synced to deptA
        Lead l1 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r1 = engine.evaluateAndAllocate(l1, systemUser, "META_ADS");
        assertTrue(r1.isAllocated());
        assertEquals(userX.getId(), l1.getAssignedTo().getId());
        assertEquals(deptA.getId(), l1.getDepartment().getId());

        // Lead 2 -> userY (next in Round Robin), department synced to deptB
        Lead l2 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r2 = engine.evaluateAndAllocate(l2, systemUser, "META_ADS");
        assertTrue(r2.isAllocated());
        assertEquals(userY.getId(), l2.getAssignedTo().getId());
        assertEquals(deptB.getId(), l2.getDepartment().getId());

        // UserX hits RAW limit (40) -> skipped, rotates back to UserY
        rawCountByUser.put(userX.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS);
        Lead l3 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r3 = engine.evaluateAndAllocate(l3, systemUser, "META_ADS");
        assertTrue(r3.isAllocated());
        assertEquals(userY.getId(), l3.getAssignedTo().getId());

        // Both UserX (RAW=40) and UserY (FU=30) at limit -> unallocated with ALL_TARGET_USERS_SKIPPED
        followUpCountByUser.put(userY.getId(), (long) LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS);
        Lead l4 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r4 = engine.evaluateAndAllocate(l4, systemUser, "META_ADS");
        assertFalse(r4.isAllocated());
        assertNull(l4.getAssignedTo());
        assertEquals(AllocationFailureReason.ALL_TARGET_USERS_SKIPPED, r4.getFailureReason());
    }

    @Test
    @DisplayName("Multi-Department Rule: pools active users across Dept A & Dept B, rotates Round Robin, and syncs lead department")
    void testMultiDepartmentRoundRobinRule() {
        UUID ruleId = UUID.randomUUID();
        AtomicReference<LeadAllocationRoundRobinState> ruleRrState = new AtomicReference<>();
        when(roundRobinStateRepository.findByRuleIdForUpdate(ruleId))
                .thenAnswer(inv -> Optional.ofNullable(ruleRrState.get()));
        when(roundRobinStateRepository.findByRuleIdAndIsDeletedFalse(ruleId))
                .thenAnswer(inv -> Optional.ofNullable(ruleRrState.get()));
        when(roundRobinStateRepository.save(any(LeadAllocationRoundRobinState.class))).thenAnswer(inv -> {
            LeadAllocationRoundRobinState s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            if (ruleId.equals(s.getRuleId())) ruleRrState.set(s);
            return s;
        });

        when(userRepository.findActiveUsersByDepartmentId(deptA.getId())).thenReturn(List.of(user1));
        when(userRepository.findActiveUsersByDepartmentId(deptB.getId())).thenReturn(List.of(userY));

        LeadAllocationRule multiDeptRule = LeadAllocationRule.builder()
                .ruleName("Multi-Dept Admissions + Science")
                .enabled(true)
                .priority(1)
                .targetType(AllocationTargetType.DEPARTMENT)
                .targetDepartments(new LinkedHashSet<>(List.of(deptA, deptB)))
                .course(courseXyz)
                .build();
        multiDeptRule.setId(ruleId);

        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(multiDeptRule));

        // userY createdAt (-9d) < user1 createdAt (-8d) -> Lead 1 goes to userY (deptB), Lead 2 goes to user1 (deptA)
        Lead l1 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r1 = engine.evaluateAndAllocate(l1, systemUser, "META_ADS");
        assertTrue(r1.isAllocated());
        assertEquals(userY.getId(), l1.getAssignedTo().getId());
        assertEquals(deptB.getId(), l1.getDepartment().getId());

        Lead l2 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r2 = engine.evaluateAndAllocate(l2, systemUser, "META_ADS");
        assertTrue(r2.isAllocated());
        assertEquals(user1.getId(), l2.getAssignedTo().getId());
        assertEquals(deptA.getId(), l2.getDepartment().getId());

        // Both over limit -> ALL_DEPARTMENT_USERS_SKIPPED
        rawCountByUser.put(userY.getId(), 40L);
        followUpCountByUser.put(user1.getId(), 30L);
        Lead l3 = buildLead(courseXyz, metaSource, null, null, null);
        AllocationEvaluationResult r3 = engine.evaluateAndAllocate(l3, systemUser, "META_ADS");
        assertFalse(r3.isAllocated());
        assertEquals(AllocationFailureReason.ALL_DEPARTMENT_USERS_SKIPPED, r3.getFailureReason());
        assertEquals(2, r3.getAttemptLog().getSkippedUsersCount());
    }

    @Test
    @DisplayName("Multi-select condition matching: OR within each condition category, AND across categories, Program & Specialization matching")
    void testMultiSelectConditionMatchingAndWildcards() {
        Program somProg = Program.builder().name("SOM").code("SOM").status(Status.ACTIVE).build();
        somProg.setId(UUID.randomUUID());
        Program soetProg = Program.builder().name("SOET").code("SOET").status(Status.ACTIVE).build();
        soetProg.setId(UUID.randomUUID());
        courseXyz.setPrograms(new HashSet<>(Set.of(somProg)));

        Board finBoard = Board.builder().name("Finance").code("FIN").active(true).build();
        finBoard.setId(UUID.randomUUID());
        Board mktBoard = Board.builder().name("Marketing").code("MKT").active(true).build();
        mktBoard.setId(UUID.randomUUID());

        LeadAllocationRule multiRule = LeadAllocationRule.builder()
                .ruleName("Multi-Select Academic & Source Rule")
                .enabled(true)
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUser(userX)
                .programs(new LinkedHashSet<>(List.of(somProg, soetProg)))
                .courses(new LinkedHashSet<>(List.of(courseXyz, courseAbc)))
                .leadSources(new LinkedHashSet<>(List.of(metaSource, webSource)))
                .boards(new LinkedHashSet<>(List.of(finBoard, mktBoard)))
                .streams(new LinkedHashSet<>(List.of(scienceStream)))
                .grades(new LinkedHashSet<>(List.of(grade12)))
                .courseTypes(new LinkedHashSet<>(List.of(ugType)))
                .build();

        when(ruleRepository.findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenReturn(List.of(multiRule));

        // Matches OR in Program (via course->program), Course, LeadSource (webSource), Board (mktBoard), Stream, Grade, CourseType
        Lead matchingLead = buildLead(courseXyz, webSource, grade12, ugType, scienceStream);
        matchingLead.setBoard(mktBoard);
        AllocationEvaluationResult resMatch = engine.evaluateAndAllocate(matchingLead, systemUser, "WEBSITE");
        assertTrue(resMatch.isAllocated());
        assertEquals(userX.getId(), matchingLead.getAssignedTo().getId());
        assertEquals(mktBoard.getId(), resMatch.getAttemptLog().getBoardId());

        // Fails AND condition when Specialization/Board does not match
        Board otherBoard = Board.builder().name("HR").code("HR").active(true).build();
        otherBoard.setId(UUID.randomUUID());
        Lead wrongBoardLead = buildLead(courseXyz, webSource, grade12, ugType, scienceStream);
        wrongBoardLead.setBoard(otherBoard);
        AllocationEvaluationResult resMismatch = engine.evaluateAndAllocate(wrongBoardLead, systemUser, "WEBSITE");
        assertFalse(resMismatch.isAllocated());
        assertEquals(AllocationAttemptStatus.NO_MATCHING_RULE, resMismatch.getStatus());

        // Fails AND condition when LeadSource does not match any of rule's LeadSources
        Lead wrongSourceLead = buildLead(courseXyz, gadsSource, grade12, ugType, scienceStream);
        wrongSourceLead.setBoard(finBoard);
        AllocationEvaluationResult resWrongSource = engine.evaluateAndAllocate(wrongSourceLead, systemUser, "GOOGLE_ADS");
        assertFalse(resWrongSource.isAllocated());
        assertEquals(AllocationAttemptStatus.NO_MATCHING_RULE, resWrongSource.getStatus());
    }
}
