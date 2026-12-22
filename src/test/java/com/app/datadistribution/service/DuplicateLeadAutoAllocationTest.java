package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.controller.LeadController;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.*;
import com.app.datadistribution.enums.RoleType;
import com.app.datadistribution.enums.SentimentCategory;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.integration.googleads.config.GoogleAdsIntegrationProperties;
import com.app.datadistribution.integration.googleads.dto.GoogleAdsWebhookRequest;
import com.app.datadistribution.integration.googleads.repository.GoogleAdsLeadEventRepository;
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
import com.app.datadistribution.service.impl.*;
import com.app.datadistribution.service.interfaces.*;
import com.app.datadistribution.service.util.LeadAcademicResolver;
import com.app.datadistribution.service.util.ProgramCourseResolver;

import jakarta.persistence.EntityManager;

@ExtendWith(MockitoExtension.class)
class DuplicateLeadAutoAllocationTest {

    @Mock private LeadRepository leadRepository;
    @Mock private LeadSourceRepository leadSourceRepository;
    @Mock private LeadStatusRepository leadStatusRepository;
    @Mock private BoardRepository boardRepository;
    @Mock private StreamRepository streamRepository;
    @Mock private GradeRepository gradeRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private LeadStatusHistoryRepository leadStatusHistoryRepository;
    @Mock private LeadFeedbackRepository leadFeedbackRepository;
    @Mock private LeadAvailedRepository leadAvailedRepository;
    @Mock private LeadAssignmentHistoryRepository leadAssignmentHistoryRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private ProgramCourseResolver programCourseResolver;
    @Mock private LeadAcademicResolver leadAcademicResolver;
    @Mock private IUserDataScopeService userDataScopeService;
    @Mock private ILeadStatusTransitionService leadStatusTransitionService;
    @Mock private com.app.datadistribution.integration.cms.service.IStudentVerificationService studentVerificationService;
    @Mock private ILocationService locationService;
    @Mock private LeadFollowUpRepository leadFollowUpRepository;
    @Mock private CrmSettingRepository crmSettingRepository;
    @Mock private LeadMapper leadMapper;
    @Mock private EntityManager entityManager;
    @Mock private ApplicationEventPublisher eventPublisher;

    // External integration mocks
    @Mock private MetaProperties metaProperties;
    @Mock private MetaWebhookEventRepository metaEventRepository;
    @Mock private IMetaGraphApiService metaGraphApiService;
    @Mock private MetaCampaignCourseResolver metaCampaignCourseResolver;
    @Mock private WebsiteLeadSubmissionRepository websiteSubmissionRepository;
    @Mock private WebsiteIntegrationProperties websiteProperties;
    @Mock private GoogleAdsIntegrationProperties googleAdsProperties;
    @Mock private GoogleAdsLeadEventRepository googleAdsEventRepository;

    private LeadDataScopeServiceImpl leadDataScopeService;
    private LeadActionEnforcementServiceImpl actionEnforcementService;
    private LeadDeduplicationServiceImpl deduplicationService;
    private CrmConfigServiceImpl crmConfigService;
    private LeadAssignmentServiceImpl assignmentService;
    private LeadServiceImpl leadService;
    private AtomicReference<CrmSetting> storedSwitchingSetting;
    private Clock fixedClock;
    private LocalDateTime fixedNow;

    private User counselor1;
    private User counselor2;
    private User hodUser;
    private User adminUser;
    private User systemUser;
    private Department salesDept;
    private LeadSource webSource;
    private LeadSource metaSource;
    private Course bbaCourse;

    private LeadStatus rawStatus;
    private LeadStatus badStatus;
    private LeadStatus notInterestedStatus;
    private LeadStatus formNotInterestedStatus;
    private LeadStatus counselingNotInterestedStatus;
    private LeadStatus notConnectedStatus;
    private LeadStatus notConnected1Status;
    private LeadStatus notConnected2Status;
    private LeadStatus notConnected3Status;
    private LeadStatus finallyNotConnectedStatus;
    private LeadStatus customNotConnectedSubstatus;
    private LeadStatus interestedStatus;
    private LeadStatus formFollowUpStatus;
    private LeadStatus registeredStatus;

    @BeforeEach
    void setUp() throws Exception {
        salesDept = Department.builder().name("Admissions").code("ADM").active(true).build();
        salesDept.setId(UUID.randomUUID());

        counselor1 = User.builder()
                .username("counselor1").firstName("Asha").lastName("Rao").email("asha@ru.ac.in")
                .departments(Set.of(salesDept)).active(true)
                .roles(Set.of(Role.builder().name(RoleType.COUNSELOR.name()).build()))
                .build();
        counselor1.setId(UUID.randomUUID());

        counselor2 = User.builder()
                .username("counselor2").firstName("Rohan").lastName("Verma").email("rohan@ru.ac.in")
                .departments(Set.of(salesDept)).active(true)
                .roles(Set.of(Role.builder().name(RoleType.COUNSELOR.name()).build()))
                .build();
        counselor2.setId(UUID.randomUUID());

        hodUser = User.builder()
                .username("hod1").firstName("Meera").lastName("Nair").email("hod@ru.ac.in")
                .departments(Set.of(salesDept)).active(true)
                .roles(Set.of(Role.builder().name(RoleType.HOD.name()).build()))
                .build();
        hodUser.setId(UUID.randomUUID());

        adminUser = User.builder()
                .username("admin1").firstName("Admin").lastName("One").email("admin@ru.ac.in")
                .active(true)
                .roles(Set.of(Role.builder().name(RoleType.ADMIN.name()).build()))
                .build();
        adminUser.setId(UUID.randomUUID());

        systemUser = User.builder()
                .username("superadmin").firstName("System").lastName("Admin").email("system@ru.ac.in")
                .active(true)
                .roles(Set.of(Role.builder().name(RoleType.SUPER_ADMIN.name()).build()))
                .build();
        systemUser.setId(UUID.randomUUID());

        webSource = LeadSource.builder().name("Website").code("WEBSITE").active(true).build();
        webSource.setId(UUID.randomUUID());
        metaSource = LeadSource.builder().name("Meta Ads").code("META_ADS").active(true).build();
        metaSource.setId(UUID.randomUUID());

        bbaCourse = Course.builder().courseName("BBA").courseCode("BBA").build();
        bbaCourse.setId(UUID.randomUUID());

        rawStatus = LeadStatus.builder().name("Raw").code("RAW").active(true).sentimentCategory(SentimentCategory.NEUTRAL).build();
        rawStatus.setId(UUID.randomUUID());
        badStatus = LeadStatus.builder().name("Bad").code("BAD").active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        badStatus.setId(UUID.randomUUID());
        notInterestedStatus = LeadStatus.builder().name("Not Interested").code("NOT_INTERESTED").active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        notInterestedStatus.setId(UUID.randomUUID());
        formNotInterestedStatus = LeadStatus.builder().name("Form Not Interested").code("FORM_NOT_INTERESTED").active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        formNotInterestedStatus.setId(UUID.randomUUID());
        counselingNotInterestedStatus = LeadStatus.builder().name("Counseling Not Interested").code("COUNSELING_NOT_INTERESTED").active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        counselingNotInterestedStatus.setId(UUID.randomUUID());

        notConnectedStatus = LeadStatus.builder().name("Not Connected").code("NOT_CONNECTED").active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        notConnectedStatus.setId(UUID.randomUUID());
        notConnected1Status = LeadStatus.builder().name("Not Connected - 1").code("NOT_CONNECTED_1").parentStatus(notConnectedStatus).active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        notConnected1Status.setId(UUID.randomUUID());
        notConnected2Status = LeadStatus.builder().name("Not Connected - 2").code("NOT_CONNECTED_2").parentStatus(notConnected1Status).active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        notConnected2Status.setId(UUID.randomUUID());
        notConnected3Status = LeadStatus.builder().name("Not Connected - 3").code("NOT_CONNECTED_3").parentStatus(notConnected2Status).active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        notConnected3Status.setId(UUID.randomUUID());
        finallyNotConnectedStatus = LeadStatus.builder().name("Finally Not Connected").code("FINALLY_NOT_CONNECTED").parentStatus(notConnected3Status).active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        finallyNotConnectedStatus.setId(UUID.randomUUID());
        customNotConnectedSubstatus = LeadStatus.builder().name("Line Busy Retry").code("CUSTOM_RETRY").parentStatus(notConnectedStatus).active(true).sentimentCategory(SentimentCategory.NEGATIVE).build();
        customNotConnectedSubstatus.setId(UUID.randomUUID());

        interestedStatus = LeadStatus.builder().name("Interested").code("INTERESTED").active(true).sentimentCategory(SentimentCategory.POSITIVE).build();
        interestedStatus.setId(UUID.randomUUID());
        formFollowUpStatus = LeadStatus.builder().name("Form Follow-Up").code("FORM_FOLLOW_UP").active(true).sentimentCategory(SentimentCategory.NEUTRAL).build();
        formFollowUpStatus.setId(UUID.randomUUID());
        registeredStatus = LeadStatus.builder().name("Registered").code("REGISTERED").active(true).sentimentCategory(SentimentCategory.POSITIVE).build();
        registeredStatus.setId(UUID.randomUUID());

        fixedNow = LocalDateTime.of(2026, 11, 20, 12, 0, 0);
        fixedClock = Clock.fixed(
                ZonedDateTime.of(fixedNow, ZoneId.of("Asia/Kolkata")).toInstant(),
                ZoneId.of("Asia/Kolkata"));
        storedSwitchingSetting = new AtomicReference<>();
        lenient().when(crmSettingRepository.findBySettingKeyAndIsDeletedFalse(ICrmConfigService.KEY_LEAD_AUTO_SWITCHING_DAYS))
                .thenAnswer(inv -> Optional.ofNullable(storedSwitchingSetting.get()));
        lenient().when(crmSettingRepository.saveAndFlush(any(CrmSetting.class)))
                .thenAnswer(inv -> {
                    CrmSetting s = inv.getArgument(0);
                    storedSwitchingSetting.set(s);
                    return s;
                });

        leadDataScopeService = new LeadDataScopeServiceImpl(userDataScopeService);
        actionEnforcementService = new LeadActionEnforcementServiceImpl(
                leadRepository, leadFollowUpRepository, userRepository, leadDataScopeService);
        deduplicationService = new LeadDeduplicationServiceImpl(leadRepository, leadStatusHistoryRepository);
        crmConfigService = new CrmConfigServiceImpl(crmSettingRepository);
        assignmentService = new LeadAssignmentServiceImpl(
                leadAssignmentHistoryRepository, leadRepository, userRepository, leadMapper, leadDataScopeService, eventPublisher);
        assignmentService.setLeadActionEnforcementService(actionEnforcementService);
        assignmentService.setLeadFollowUpRepository(leadFollowUpRepository);
        assignmentService.setCrmConfigService(crmConfigService);
        assignmentService.setClock(fixedClock);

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
        leadService.setLeadAssignmentService(assignmentService);

        // Wire default field/event beans via reflection for clean construction
        var enforcementField = LeadServiceImpl.class.getDeclaredField("leadActionEnforcementService");
        enforcementField.setAccessible(true);
        enforcementField.set(leadService, actionEnforcementService);
        var publisherField = LeadServiceImpl.class.getDeclaredField("eventPublisher");
        publisherField.setAccessible(true);
        publisherField.set(leadService, eventPublisher);

        lenient().when(leadAcademicResolver.resolveLeadAcademicMappings(any(), any(), any(), any()))
                .thenReturn(LeadAcademicResolutionResult.builder()
                        .programs(new HashSet<>())
                        .interestedCourses(new HashSet<>())
                        .build());
        lenient().when(leadSourceRepository.findById(webSource.getId())).thenReturn(Optional.of(webSource));
        lenient().when(leadSourceRepository.findById(metaSource.getId())).thenReturn(Optional.of(metaSource));
        lenient().when(leadStatusRepository.findByCodeIgnoreCase("RAW")).thenReturn(Optional.of(rawStatus));
        lenient().when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            return l;
        });
        lenient().when(leadAssignmentHistoryRepository.save(any(LeadAssignmentHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(leadStatusHistoryRepository.save(any(LeadStatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(leadMapper.toDto(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            return LeadResponse.builder()
                    .id(l.getId())
                    .leadCode(l.getLeadCode())
                    .fullName(l.getFullName())
                    .phoneNumber(l.getPhoneNumber())
                    .email(l.getEmail())
                    .multiSource(l.isMultiSource())
                    .build();
        });

        setAuthenticatedUser(counselor1, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SELF)
                .userId(counselor1.getId())
                .isCounsellor(true)
                .build());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuthenticatedUser(User user, UserDataScope scope) throws Exception {
        SecurityContext ctx = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);
        lenient().when(auth.isAuthenticated()).thenReturn(true);
        lenient().when(auth.getName()).thenReturn(user.getUsername());
        lenient().when(auth.getPrincipal()).thenReturn(user.getUsername());
        lenient().when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);

        lenient().when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        lenient().when(userDataScopeService.getScopeForCurrentUser()).thenReturn(scope);
    }

    private Lead buildExistingLead(LeadStatus status, User assignee, LeadSource initialSource) {
        Lead lead = Lead.builder()
                .leadCode("LEAD-DUP-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .fullName("Akshat Gupta")
                .phoneNumber("9876543210")
                .email("akshat@example.com")
                .currentStatus(status)
                .assignedTo(assignee)
                .leadSources(new HashSet<>(Set.of(initialSource)))
                .interestedCourses(new HashSet<>(Set.of(bbaCourse)))
                .course(bbaCourse)
                .statusHistories(new ArrayList<>())
                .assignmentHistories(new ArrayList<>())
                .active(true)
                .build();
        lead.setId(UUID.randomUUID());
        lead.setCreatedAt(LocalDateTime.now().minusDays(2));
        lead.setUpdatedAt(LocalDateTime.now().minusDays(1));
        return lead;
    }

    private void stubCandidateLookup(Lead lead) {
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(lead));
        lenient().when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        lenient().when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
    }

    private LeadRequest manualDuplicateRequest(String phone, String email, List<UUID> sourceIds) {
        return LeadRequest.builder()
                .fullName("Akshat Gupta")
                .phoneNumber(phone)
                .email(email)
                .leadSourceIds(sourceIds)
                .build();
    }

    @Test
    @DisplayName("1 & 12: Existing RAW unallocated lead matched by normalized mobile allocates to creator")
    void testRawUnallocated_SameNormalizedMobile_AllocatesToCreator() throws Exception {
        Lead existing = buildExistingLead(rawStatus, null, webSource);
        stubCandidateLookup(existing);

        LeadResponse res = leadService.create(manualDuplicateRequest("+91-98765 43210", "akshat@example.com", List.of(webSource.getId())));

        assertTrue(res.isExistingLeadMatched());
        assertEquals("MATCHED", res.getCreationOutcome());
        assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()));
        assertEquals(LeadAssignmentServiceImpl.DUPLICATE_AUTO_ALLOCATION_REASON, res.getDuplicateAllocationReason());
        assertEquals(counselor1.getId(), existing.getAssignedTo().getId());
        assertEquals(salesDept.getId(), existing.getDepartment().getId());
        assertEquals(rawStatus.getId(), existing.getCurrentStatus().getId());
    }

    @Test
    @DisplayName("2 & 13: Existing RAW unallocated lead with normalized same email (plus Rule B different email rejected)")
    void testRawUnallocated_NormalizedEmail_AllocatesAndRuleBStillSeparatesDifferentEmail() throws Exception {
        Lead existing = buildExistingLead(rawStatus, null, webSource);
        stubCandidateLookup(existing);

        LeadResponse matched = leadService.create(manualDuplicateRequest("09876543210", "  AKSHAT@EXAMPLE.COM ", List.of(webSource.getId())));
        assertTrue(matched.isExistingLeadMatched());
        assertTrue(Boolean.TRUE.equals(matched.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor1.getId(), existing.getAssignedTo().getId());

        // Rule B: same mobile + name, different non-empty email -> creates new lead instead of merging
        Lead otherLead = buildExistingLead(rawStatus, null, webSource);
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(otherLead));
        when(leadMapper.toEntity(any(LeadRequest.class))).thenAnswer(inv -> new Lead());

        LeadResponse created = leadService.create(manualDuplicateRequest("9876543210", "other@example.com", List.of(webSource.getId())));
        assertFalse(created.isExistingLeadMatched());
        assertEquals("CREATED", created.getCreationOutcome());
        assertNull(otherLead.getAssignedTo());
    }

    @Test
    @DisplayName("3 & 4: Existing BAD and NOT_INTERESTED unallocated leads allocate to creator without resetting status")
    void testBadAndNotInterested_Unallocated_AllocateToCreator() throws Exception {
        Lead badLead = buildExistingLead(badStatus, null, webSource);
        stubCandidateLookup(badLead);
        LeadResponse badRes = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertTrue(Boolean.TRUE.equals(badRes.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor1.getId(), badLead.getAssignedTo().getId());
        assertEquals(badStatus.getId(), badLead.getCurrentStatus().getId());

        for (LeadStatus niStatus : List.of(notInterestedStatus, formNotInterestedStatus, counselingNotInterestedStatus)) {
            Lead niLead = buildExistingLead(niStatus, null, webSource);
            stubCandidateLookup(niLead);
            LeadResponse res = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
            assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()), "Expected auto-allocation for " + niStatus.getCode());
            assertEquals(counselor1.getId(), niLead.getAssignedTo().getId());
            assertEquals(niStatus.getId(), niLead.getCurrentStatus().getId());
        }
    }

    @Test
    @DisplayName("5 & 6: NOT_CONNECTED and ALL project substatuses (1, 2, 3, FINALLY_NOT_CONNECTED, custom child) allocate to creator")
    void testNotConnectedAndAllSubstatuses_AllocateToCreator() throws Exception {
        List<LeadStatus> allNotConnected = List.of(
                notConnectedStatus,
                notConnected1Status,
                notConnected2Status,
                notConnected3Status,
                finallyNotConnectedStatus,
                customNotConnectedSubstatus
        );

        for (LeadStatus status : allNotConnected) {
            Lead existing = buildExistingLead(status, null, webSource);
            stubCandidateLookup(existing);

            LeadResponse res = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
            assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()),
                    "Expected auto-allocation for status " + status.getCode());
            assertEquals(counselor1.getId(), existing.getAssignedTo().getId());
            assertEquals(status.getId(), existing.getCurrentStatus().getId());
        }
    }

    @Test
    @DisplayName("7 & 23: Already allocated eligible lead is NEVER reallocated; Counselor RBAC rejects unauthorized cross-owner edit")
    void testAlreadyAllocatedLead_PreservesOwnerAndEnforcesRbac() throws Exception {
        Lead allocatedToCounselor2 = buildExistingLead(rawStatus, counselor2, webSource);
        stubCandidateLookup(allocatedToCounselor2);

        // Counselor1 (SELF scope) cannot hijack or edit counselor2's allocated lead
        assertThrows(UnauthorizedException.class, () ->
                leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId()))));
        assertEquals(counselor2.getId(), allocatedToCounselor2.getAssignedTo().getId());

        // Admin creates duplicate of allocatedToCounselor2 -> enriches safely but preserves counselor2 ownership
        setAuthenticatedUser(adminUser, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SYSTEM)
                .userId(adminUser.getId())
                .isAdmin(true)
                .build());
        LeadResponse adminRes = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(metaSource.getId())));
        assertTrue(adminRes.isExistingLeadMatched());
        assertFalse(Boolean.TRUE.equals(adminRes.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor2.getId(), allocatedToCounselor2.getAssignedTo().getId());
        verify(leadAssignmentHistoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("8 & 9: Ineligible statuses (INTERESTED, FORM_FOLLOW_UP, REGISTERED) are NOT auto-allocated")
    void testIneligibleStatuses_DoNotAutoAllocate() throws Exception {
        setAuthenticatedUser(adminUser, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SYSTEM)
                .userId(adminUser.getId())
                .isAdmin(true)
                .build());

        for (LeadStatus ineligible : List.of(interestedStatus, formFollowUpStatus, registeredStatus)) {
            Lead existing = buildExistingLead(ineligible, null, webSource);
            stubCandidateLookup(existing);

            LeadResponse res = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
            assertTrue(res.isExistingLeadMatched());
            assertFalse(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()),
                    "Should NOT auto-allocate status " + ineligible.getCode());
            assertNull(existing.getAssignedTo());
        }
        verify(leadAssignmentHistoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("10 & 11: No matching lead creates normally; ambiguous multiple matches preserve safe resolution without auto-allocation")
    void testNoMatchAndAmbiguousMultipleMatches() throws Exception {
        // 10. No matching lead
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(Collections.emptyList());
        when(leadMapper.toEntity(any(LeadRequest.class))).thenAnswer(inv -> new Lead());

        LeadResponse created = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertEquals("CREATED", created.getCreationOutcome());
        assertFalse(created.isExistingLeadMatched());

        // 11. Multiple matching candidates (ambiguous) -> picks recent for enrichment, does NOT auto-allocate
        setAuthenticatedUser(adminUser, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SYSTEM)
                .userId(adminUser.getId())
                .isAdmin(true)
                .build());
        Lead older = buildExistingLead(rawStatus, null, webSource);
        older.setUpdatedAt(LocalDateTime.now().minusDays(5));
        Lead newer = buildExistingLead(rawStatus, null, webSource);
        newer.setUpdatedAt(LocalDateTime.now().minusHours(2));
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(older, newer));

        LeadResponse ambigRes = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertTrue(ambigRes.isExistingLeadMatched());
        assertFalse(Boolean.TRUE.equals(ambigRes.getAutoAllocatedOnDuplicate()));
        assertTrue(ambigRes.getDuplicateAllocationReason().contains("ambiguous"));
        assertNull(older.getAssignedTo());
        assertNull(newer.getAssignedTo());
    }

    @Test
    @DisplayName("14 & 15: Missing email Rule C allocates safely; frontend assignedToUserId is ignored in favor of non-admin creator")
    void testMissingEmailAndCreatorSecurityOverride() throws Exception {
        setAuthenticatedUser(counselor1, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SELF)
                .userId(counselor1.getId())
                .isCounsellor(true)
                .build());

        Lead existingNoEmail = buildExistingLead(rawStatus, null, webSource);
        existingNoEmail.setEmail(null);
        stubCandidateLookup(existingNoEmail);
        lenient().when(userRepository.findById(counselor2.getId())).thenReturn(Optional.of(counselor2));

        // Request tries passing counselor2 as assignedToUserId -> must allocate to authenticated creator (counselor1)
        LeadRequest req = LeadRequest.builder()
                .fullName("Akshat Gupta")
                .phoneNumber("9876543210")
                .email("akshat@example.com")
                .assignedToUserId(counselor2.getId())
                .leadSourceIds(List.of(metaSource.getId()))
                .build();

        LeadResponse res = leadService.create(req);
        assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor1.getId(), existingNoEmail.getAssignedTo().getId());
        assertEquals("akshat@example.com", existingNoEmail.getEmail());
    }

    @Test
    @DisplayName("16-19: Unauthenticated/external ingestion (createLeadFromExternal, Meta, Website, Google Ads) NEVER auto-allocates")
    void testExternalIntegrations_NeverAutoAllocate() throws Exception {
        SecurityContextHolder.clearContext();

        // 16. createLeadFromExternal stays unallocated
        when(leadMapper.toEntity(any(LeadRequest.class))).thenAnswer(inv -> new Lead());
        leadService.createLeadFromExternal(manualDuplicateRequest("9876543210", "ext@example.com", List.of(metaSource.getId())), systemUser, "Meta import");
        verify(leadAssignmentHistoryRepository, never()).save(any());

        // Existing unallocated RAW lead for external deduplication
        Lead existingRaw = buildExistingLead(rawStatus, null, webSource);
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(existingRaw));

        // 17. Meta Lead Ingestion
        when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(systemUser));
        when(metaProperties.getSystemUsername()).thenReturn("superadmin");
        when(leadSourceRepository.findByCodeIgnoreCase("META_ADS")).thenReturn(Optional.of(metaSource));
        when(metaCampaignCourseResolver.resolve(any(), any())).thenReturn(
                MetaCampaignCourseResolver.MetaCourseResolutionResult.noMatch("N/A", null, null, List.of(), false));
        when(metaGraphApiService.retrieveLead("lg_1")).thenReturn(MetaLeadResponseDTO.builder()
                .id("lg_1").fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Akshat Gupta")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("9876543210")),
                        new MetaLeadFieldDataDTO("email", List.of("akshat@example.com"))
                )).build());

        MetaLeadIngestionServiceImpl metaIngestion = new MetaLeadIngestionServiceImpl(
                metaProperties, metaEventRepository, metaGraphApiService, leadService,
                leadSourceRepository, courseRepository, programRepository, userRepository,
                metaCampaignCourseResolver, deduplicationService, leadMapper);
        MetaWebhookEvent metaEvent = MetaWebhookEvent.builder()
                .leadgenId("lg_1").status(MetaWebhookEventStatus.PENDING).maxRetries(3).build();
        metaIngestion.processEvent(metaEvent);
        assertNull(existingRaw.getAssignedTo(), "Meta lead ingestion must NOT allocate matched lead to superadmin");

        // 18. Website Lead Ingestion
        when(leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse("WEBSITE_FEES_INQUIRY")).thenReturn(Optional.of(webSource));
        when(websiteProperties.getSystemUsername()).thenReturn("superadmin");
        WebsiteLeadServiceImpl websiteService = new WebsiteLeadServiceImpl(
                leadService, leadSourceRepository, courseRepository, programRepository, userRepository,
                websiteSubmissionRepository, websiteProperties, deduplicationService);
        WebsiteLeadRequestDTO webReq = new WebsiteLeadRequestDTO();
        webReq.setSourceCode("WEBSITE_FEES_INQUIRY");
        webReq.setName("Akshat Gupta");
        webReq.setMobile("9876543210");
        webReq.setEmail("akshat@example.com");
        websiteService.ingestLead(webReq, "127.0.0.1");
        assertNull(existingRaw.getAssignedTo(), "Website lead ingestion must NOT allocate matched lead to superadmin");

        // 19. Google Ads Lead Ingestion
        com.app.datadistribution.integration.googleads.security.GoogleAdsWebhookValidator gValidator =
                mock(com.app.datadistribution.integration.googleads.security.GoogleAdsWebhookValidator.class);
        when(leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse("GOOGLE_ADS")).thenReturn(Optional.of(webSource));
        when(googleAdsProperties.getSystemUsername()).thenReturn("superadmin");
        GoogleAdsWebhookServiceImpl googleAdsService = new GoogleAdsWebhookServiceImpl(
                googleAdsProperties, gValidator, googleAdsEventRepository, new GoogleAdsLeadMapper(),
                leadService, deduplicationService, leadSourceRepository, courseRepository, programRepository, userRepository);
        GoogleAdsWebhookRequest gReq = GoogleAdsWebhookRequest.builder()
                .leadId("gads_1")
                .googleKey("valid_key")
                .isTest(false)
                .userColumnData(List.of(
                        new GoogleAdsWebhookRequest.UserColumnData("FULL_NAME", "Akshat Gupta", null),
                        new GoogleAdsWebhookRequest.UserColumnData("PHONE_NUMBER", "+919876543210", null),
                        new GoogleAdsWebhookRequest.UserColumnData("EMAIL", "akshat@example.com", null)
                ))
                .build();
        googleAdsService.processWebhook(gReq, "{}");
        assertNull(existingRaw.getAssignedTo(), "Google Ads lead ingestion must NOT allocate matched lead to superadmin");
        verify(leadAssignmentHistoryRepository, never()).save(any());
    }

    @Test
    @DisplayName("20, 22 & 24: Preserves sources, historical allocations, and records DUPLICATE_LEAD_CREATION_AUTO_ALLOCATION history + event")
    void testAuditHistorySourcePreservationAndHistoricalAllocations() throws Exception {
        Lead existing = buildExistingLead(rawStatus, null, webSource);
        String originalCode = existing.getLeadCode();
        UUID originalId = existing.getId();
        // Prior historical allocation (was previously counselor2, later unassigned)
        LeadAssignmentHistory priorHistory = LeadAssignmentHistory.builder()
                .lead(existing).oldAssignedUser(counselor2).newAssignedUser(null).remarks("UNASSIGNED_OLD").build();
        existing.getAssignmentHistories().add(priorHistory);
        stubCandidateLookup(existing);

        LeadResponse res = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(metaSource.getId())));

        assertEquals(originalId, res.getId());
        assertEquals(originalCode, res.getLeadCode());
        assertTrue(res.isMultiSource());
        assertEquals(2, existing.getLeadSources().size());
        assertTrue(existing.getLeadSources().contains(webSource));
        assertTrue(existing.getLeadSources().contains(metaSource));

        // Verify assignment history preserved + new entry added cleanly
        assertEquals(2, existing.getAssignmentHistories().size());
        ArgumentCaptor<LeadAssignmentHistory> histCaptor = ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadAssignmentHistoryRepository, times(1)).save(histCaptor.capture());
        assertNull(histCaptor.getValue().getOldAssignedUser());
        assertEquals(counselor1.getId(), histCaptor.getValue().getNewAssignedUser().getId());
        assertEquals(counselor1.getId(), histCaptor.getValue().getChangedByUser().getId());
        assertEquals("DUPLICATE_LEAD_CREATION_AUTO_ALLOCATION", histCaptor.getValue().getRemarks());

        verify(eventPublisher, times(1)).publishEvent(any(com.app.datadistribution.event.LeadAllocatedEvent.class));

        // Verify LeadController.create returns HTTP 200 OK and descriptive auto-allocation message
        Lead secondUnallocated = buildExistingLead(badStatus, null, webSource);
        stubCandidateLookup(secondUnallocated);
        LeadController controller = new LeadController(leadService, null, null, assignmentService, null, null, null, actionEnforcementService, deduplicationService, null);
        ResponseEntity<ApiResponse<LeadResponse>> ctrlResp = controller.create(
                manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertEquals(HttpStatus.OK, ctrlResp.getStatusCode());
        assertNotNull(ctrlResp.getBody());
        assertTrue(ctrlResp.getBody().getMessage().contains("automatically allocated to you"));
        assertTrue(Boolean.TRUE.equals(ctrlResp.getBody().getData().getAutoAllocatedOnDuplicate()));
        assertNotNull(LeadController.class.getMethod("create", LeadRequest.class).getAnnotation(PreAuthorize.class));
    }

    @Test
    @DisplayName("21: Concurrent duplicate lead creation allocates lead to exactly ONE creator with no duplicate allocations")
    void testConcurrentDuplicateLeadCreation_AllocatesOnlyOnce() throws Exception {
        Lead sharedLead = buildExistingLead(rawStatus, null, webSource);
        when(leadRepository.findCandidateLeadsByPhone(anyString(), anyString())).thenReturn(List.of(sharedLead));
        when(leadRepository.findByIdForUpdate(sharedLead.getId())).thenReturn(Optional.of(sharedLead));
        when(userRepository.findByUsername("counselor1")).thenReturn(Optional.of(counselor1));
        when(userRepository.findByUsername("counselor2")).thenReturn(Optional.of(counselor2));

        UserDataScope scope1 = UserDataScope.builder().scopeType(UserDataScope.ScopeType.SELF).userId(counselor1.getId()).isCounsellor(true).build();
        UserDataScope scope2 = UserDataScope.builder().scopeType(UserDataScope.ScopeType.SELF).userId(counselor2.getId()).isCounsellor(true).build();
        when(userDataScopeService.getScopeForCurrentUser()).thenAnswer(inv -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            return (auth != null && "counselor1".equals(auth.getName())) ? scope1 : scope2;
        });

        AtomicInteger allocatedSuccessCount = new AtomicInteger(0);
        AtomicInteger rejectedOrSkippedCount = new AtomicInteger(0);
        AtomicReference<Throwable> unexpectedError = new AtomicReference<>();

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Runnable task1 = () -> {
            try {
                SecurityContext ctx = mock(SecurityContext.class);
                Authentication auth = mock(Authentication.class);
                when(auth.isAuthenticated()).thenReturn(true);
                when(auth.getName()).thenReturn("counselor1");
                when(ctx.getAuthentication()).thenReturn(auth);
                SecurityContextHolder.setContext(ctx);
                startLatch.await();
                LeadResponse r = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
                if (Boolean.TRUE.equals(r.getAutoAllocatedOnDuplicate())) {
                    allocatedSuccessCount.incrementAndGet();
                } else {
                    rejectedOrSkippedCount.incrementAndGet();
                }
            } catch (UnauthorizedException ex) {
                rejectedOrSkippedCount.incrementAndGet();
            } catch (Throwable t) {
                unexpectedError.set(t);
            } finally {
                SecurityContextHolder.clearContext();
                doneLatch.countDown();
            }
        };

        Runnable task2 = () -> {
            try {
                SecurityContext ctx = mock(SecurityContext.class);
                Authentication auth = mock(Authentication.class);
                when(auth.isAuthenticated()).thenReturn(true);
                when(auth.getName()).thenReturn("counselor2");
                when(ctx.getAuthentication()).thenReturn(auth);
                SecurityContextHolder.setContext(ctx);
                startLatch.await();
                LeadResponse r = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
                if (Boolean.TRUE.equals(r.getAutoAllocatedOnDuplicate())) {
                    allocatedSuccessCount.incrementAndGet();
                } else {
                    rejectedOrSkippedCount.incrementAndGet();
                }
            } catch (UnauthorizedException ex) {
                rejectedOrSkippedCount.incrementAndGet();
            } catch (Throwable t) {
                unexpectedError.set(t);
            } finally {
                SecurityContextHolder.clearContext();
                doneLatch.countDown();
            }
        };

        // Ensure mock SecurityContext per thread via ThreadLocal (setAuthenticatedUser sets SecurityContextHolder)
        Future<?> f1 = pool.submit(task1);
        Future<?> f2 = pool.submit(task2);
        startLatch.countDown();
        assertTrue(doneLatch.await(10, TimeUnit.SECONDS));
        f1.get();
        f2.get();
        pool.shutdown();

        assertNull(unexpectedError.get(), "Unexpected error during concurrent test: " + unexpectedError.get());
        assertEquals(1, allocatedSuccessCount.get(), "Exactly ONE thread should auto-allocate the unallocated duplicate");
        assertEquals(1, rejectedOrSkippedCount.get(), "Second concurrent thread must NOT allocate or hijack");
        assertNotNull(sharedLead.getAssignedTo());
        verify(leadAssignmentHistoryRepository, times(1)).save(any(LeadAssignmentHistory.class));
    }

    @Test
    @DisplayName("25: Follow-up lead older than 15 days auto-switches to non-admin creator with Reassigned event and history")
    void testFollowUpLeadOlderThanConfiguredDays_SwitchesToCreator() throws Exception {
        LeadStatus continuousFollowUp = LeadStatus.builder()
                .name("Continuous Follow Up").code("CONTINUOUS_FOLLOW_UP").isFollowUpStatus(true).active(true).build();
        continuousFollowUp.setId(UUID.randomUUID());

        Lead lead = buildExistingLead(continuousFollowUp, counselor2, webSource);
        UUID originalId = lead.getId();
        String originalCode = lead.getLeadCode();

        LeadFollowUp staleFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(fixedNow.minusDays(15).minusMinutes(1))
                .status(com.app.datadistribution.enums.FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(counselor2)
                .build();
        staleFollowUp.setId(UUID.randomUUID());
        staleFollowUp.setCreatedAt(fixedNow.minusDays(16));

        stubCandidateLookup(lead);
        when(leadFollowUpRepository.findActiveFollowUpsByLeadId(lead.getId())).thenReturn(List.of(staleFollowUp));

        LeadResponse res = leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(metaSource.getId())));

        assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()));
        assertEquals(originalId, lead.getId());
        assertEquals(originalCode, lead.getLeadCode());
        assertEquals(counselor1.getId(), lead.getAssignedTo().getId());

        ArgumentCaptor<LeadAssignmentHistory> histCaptor = ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadAssignmentHistoryRepository, times(1)).save(histCaptor.capture());
        assertEquals(counselor2.getId(), histCaptor.getValue().getOldAssignedUser().getId());
        assertEquals(counselor1.getId(), histCaptor.getValue().getNewAssignedUser().getId());
        assertEquals(LeadAssignmentServiceImpl.DUPLICATE_FOLLOWUP_AUTO_SWITCH_REASON, histCaptor.getValue().getRemarks());
        verify(eventPublisher, times(1)).publishEvent(any(com.app.datadistribution.event.LeadReassignedEvent.class));
    }

    @Test
    @DisplayName("26 & 27: Follow-up exactly 15 days old or newer does NOT switch; dynamic config change applies immediately")
    void testFollowUpBoundaryAndDynamicConfigUpdate() throws Exception {
        LeadStatus counselingFollowUp = LeadStatus.builder()
                .name("Counseling Follow Up").code("COUNSELING_FOLLOW_UP").isFollowUpStatus(true).active(true).build();
        counselingFollowUp.setId(UUID.randomUUID());

        Lead exactBoundaryLead = buildExistingLead(counselingFollowUp, counselor2, webSource);
        LeadFollowUp exact15Days = LeadFollowUp.builder()
                .lead(exactBoundaryLead)
                .followUpDate(fixedNow.minusDays(15))
                .status(com.app.datadistribution.enums.FollowUpStatus.PENDING)
                .completed(false)
                .build();
        exact15Days.setId(UUID.randomUUID());
        exact15Days.setCreatedAt(fixedNow.minusDays(15));

        stubCandidateLookup(exactBoundaryLead);
        when(leadFollowUpRepository.findActiveFollowUpsByLeadId(exactBoundaryLead.getId())).thenReturn(List.of(exact15Days));

        // Exact 15-day boundary must NOT switch under 15-day default -> counselor1 rejected by SELF RBAC
        assertThrows(UnauthorizedException.class, () ->
                leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId()))));
        assertEquals(counselor2.getId(), exactBoundaryLead.getAssignedTo().getId());

        // Dynamic Admin update to 10 days -> immediately switches same 15-day-old follow-up without restart!
        crmConfigService.updateConfig(com.app.datadistribution.dto.settings.UpdateCrmConfigRequest.builder()
                .leadAutoSwitchingDays(10)
                .build());
        LeadResponse switchedRes = leadService.create(
                manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertTrue(Boolean.TRUE.equals(switchedRes.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor1.getId(), exactBoundaryLead.getAssignedTo().getId());

        // Dynamic Admin update to 30 days -> 20-day-old lead no longer switches (even when checked by HOD!)
        crmConfigService.updateConfig(com.app.datadistribution.dto.settings.UpdateCrmConfigRequest.builder()
                .leadAutoSwitchingDays(30)
                .build());
        setAuthenticatedUser(hodUser, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.DEPARTMENT)
                .userId(hodUser.getId())
                .departmentUserIds(Set.of(counselor1.getId(), counselor2.getId(), hodUser.getId()))
                .isHod(true)
                .build());
        Lead twentyDaysOldLead = buildExistingLead(counselingFollowUp, counselor2, webSource);
        LeadFollowUp followUp20d = LeadFollowUp.builder()
                .lead(twentyDaysOldLead)
                .followUpDate(fixedNow.minusDays(20))
                .status(com.app.datadistribution.enums.FollowUpStatus.MISSED)
                .completed(false)
                .build();
        followUp20d.setId(UUID.randomUUID());
        followUp20d.setCreatedAt(fixedNow.minusDays(21));
        stubCandidateLookup(twentyDaysOldLead);
        when(leadFollowUpRepository.findActiveFollowUpsByLeadId(twentyDaysOldLead.getId())).thenReturn(List.of());
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(twentyDaysOldLead.getId())).thenReturn(List.of(followUp20d));

        LeadResponse hodRes = leadService.create(
                manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertFalse(Boolean.TRUE.equals(hodRes.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor2.getId(), twentyDaysOldLead.getAssignedTo().getId());
    }

    @Test
    @DisplayName("28 & 29: Last Connected Time older than 15 days triggers switch; recent or missing timestamps never fabricate age")
    void testLastConnectedTimeSwitchingAndNullSafety() throws Exception {
        LeadFollowUp recentFollowUp = LeadFollowUp.builder()
                .followUpDate(fixedNow.minusDays(2))
                .status(com.app.datadistribution.enums.FollowUpStatus.PENDING)
                .completed(false)
                .build();
        recentFollowUp.setId(UUID.randomUUID());
        recentFollowUp.setCreatedAt(fixedNow.minusDays(2));

        // 28. Recent follow-up, but lastContactedAt is 20 days ago -> switches!
        Lead staleLastContactLead = buildExistingLead(formFollowUpStatus, counselor2, webSource);
        staleLastContactLead.setLastContactedAt(fixedNow.minusDays(20));
        recentFollowUp.setLead(staleLastContactLead);
        stubCandidateLookup(staleLastContactLead);
        when(leadFollowUpRepository.findActiveFollowUpsByLeadId(staleLastContactLead.getId())).thenReturn(List.of(recentFollowUp));

        LeadResponse res = leadService.create(
                manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId())));
        assertTrue(Boolean.TRUE.equals(res.getAutoAllocatedOnDuplicate()));
        assertEquals(counselor1.getId(), staleLastContactLead.getAssignedTo().getId());

        // 29. Missing follow-ups & null lastContactedAt, even with old lead.createdAt/updatedAt -> MUST NOT switch
        Lead oldCreatedOnlyLead = buildExistingLead(formFollowUpStatus, counselor2, webSource);
        oldCreatedOnlyLead.setCreatedAt(fixedNow.minusDays(45));
        oldCreatedOnlyLead.setUpdatedAt(fixedNow.minusDays(40));
        oldCreatedOnlyLead.setLastContactedAt(null);
        oldCreatedOnlyLead.setNextFollowUpDate(null);
        stubCandidateLookup(oldCreatedOnlyLead);
        when(leadFollowUpRepository.findActiveFollowUpsByLeadId(oldCreatedOnlyLead.getId())).thenReturn(List.of());
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(oldCreatedOnlyLead.getId())).thenReturn(List.of());

        assertThrows(UnauthorizedException.class, () ->
                leadService.create(manualDuplicateRequest("9876543210", "akshat@example.com", List.of(webSource.getId()))));
        assertEquals(counselor2.getId(), oldCreatedOnlyLead.getAssignedTo().getId());
    }

    @Test
    @DisplayName("30: Admin and Super Admin users NEVER trigger auto-allocation or follow-up switching")
    void testAdminAndSuperAdminExclusion() throws Exception {
        for (User privilegedUser : List.of(adminUser, systemUser)) {
            setAuthenticatedUser(privilegedUser, UserDataScope.builder()
                    .scopeType(UserDataScope.ScopeType.SYSTEM)
                    .userId(privilegedUser.getId())
                    .isAdmin(true)
                    .build());

            // Unallocated RAW lead remains unallocated when created by Admin / Super Admin
            Lead unallocatedRaw = buildExistingLead(rawStatus, null, webSource);
            stubCandidateLookup(unallocatedRaw);
            LeadResponse rawRes = leadService.create(
                    manualDuplicateRequest("9876543210", "akshat@example.com", List.of(metaSource.getId())));
            assertTrue(rawRes.isExistingLeadMatched());
            assertFalse(Boolean.TRUE.equals(rawRes.getAutoAllocatedOnDuplicate()));
            assertNull(unallocatedRaw.getAssignedTo());

            // Stale 30-day-old follow-up lead assigned to counselor2 remains assigned to counselor2
            Lead staleFollowUpLead = buildExistingLead(formFollowUpStatus, counselor2, webSource);
            staleFollowUpLead.setLastContactedAt(fixedNow.minusDays(30));
            stubCandidateLookup(staleFollowUpLead);
            LeadResponse fuRes = leadService.create(
                    manualDuplicateRequest("9876543210", "akshat@example.com", List.of(metaSource.getId())));
            assertTrue(fuRes.isExistingLeadMatched());
            assertFalse(Boolean.TRUE.equals(fuRes.getAutoAllocatedOnDuplicate()));
            assertEquals(counselor2.getId(), staleFollowUpLead.getAssignedTo().getId());
        }
        verify(leadAssignmentHistoryRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any());
    }
}
