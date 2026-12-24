package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.dto.lead.FollowUpOpenResponseDTO;
import com.app.datadistribution.dto.lead.LeadActionEnforcementDTO;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadFollowUp;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.FollowUpStatus;
import com.app.datadistribution.enums.RoleType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.LeadFollowUpRepository;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.impl.LeadActionEnforcementServiceImpl;
import com.app.datadistribution.service.impl.LeadFollowUpServiceImpl;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;
import com.app.datadistribution.service.interfaces.ILeadStatusTransitionService;

@ExtendWith(MockitoExtension.class)
public class LeadActionEnforcementServiceTest {

    @Mock
    private LeadRepository leadRepository;

    @Mock
    private LeadFollowUpRepository leadFollowUpRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ILeadDataScopeService leadDataScopeService;

    @Mock
    private LeadMapper leadMapper;

    @Mock
    private ILeadStatusTransitionService leadStatusTransitionService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private LeadActionEnforcementServiceImpl enforcementService;

    private LeadFollowUpServiceImpl followUpService;

    private User counselor;
    private User otherCounselor;
    private User admin;
    private Lead lead;
    private LeadStatus rawStatus;
    private LeadStatus registeredStatus;
    private LeadStatus notConnectedStatus;
    private LeadStatus notConnectedSubStatus;
    private LeadStatus badStatus;

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Kolkata");

    @BeforeEach
    void setUp() throws Exception {
        followUpService = new LeadFollowUpServiceImpl(
                leadFollowUpRepository,
                leadRepository,
                null,
                userRepository,
                leadMapper,
                leadDataScopeService,
                leadStatusTransitionService,
                eventPublisher,
                enforcementService
        );

        Role counselorRole = Role.builder().name(RoleType.COUNSELOR.name()).build();
        Role adminRole = Role.builder().name(RoleType.ADMIN.name()).build();

        counselor = User.builder()
                .firstName("John")
                .lastName("Counselor")
                .username("counselor1")
                .roles(Set.of(counselorRole))
                .build();
        counselor.setId(UUID.randomUUID());

        otherCounselor = User.builder()
                .firstName("Jane")
                .lastName("Counselor")
                .username("counselor2")
                .roles(Set.of(counselorRole))
                .build();
        otherCounselor.setId(UUID.randomUUID());

        admin = User.builder()
                .firstName("Admin")
                .lastName("User")
                .username("admin1")
                .roles(Set.of(adminRole))
                .build();
        admin.setId(UUID.randomUUID());

        rawStatus = LeadStatus.builder().name("Raw").code("RAW").active(true).build();
        rawStatus.setId(UUID.randomUUID());

        registeredStatus = LeadStatus.builder().name("Registered").code("REGISTERED").active(true).build();
        registeredStatus.setId(UUID.randomUUID());

        notConnectedStatus = LeadStatus.builder().name("Not Connected").code("NOT_CONNECTED").active(true).build();
        notConnectedStatus.setId(UUID.randomUUID());

        notConnectedSubStatus = LeadStatus.builder()
                .name("Not Connected - 1")
                .code("NOT_CONNECTED_1")
                .parentStatus(notConnectedStatus)
                .active(true)
                .build();
        notConnectedSubStatus.setId(UUID.randomUUID());

        badStatus = LeadStatus.builder().name("Bad").code("BAD").active(true).build();
        badStatus.setId(UUID.randomUUID());

        lead = Lead.builder()
                .leadCode("LEAD-001")
                .fullName("Test Student")
                .phoneNumber("9876543210")
                .assignedTo(counselor)
                .currentStatus(rawStatus)
                .build();
        lead.setId(UUID.randomUUID());

        // Setup mock SecurityContext
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        lenient().when(authentication.isAuthenticated()).thenReturn(true);
        lenient().when(authentication.getName()).thenReturn("counselor1");
        lenient().when(authentication.getPrincipal()).thenReturn("counselor1");
        lenient().when(securityContext.getAuthentication()).thenReturn(authentication);
        SecurityContextHolder.setContext(securityContext);

        lenient().when(userRepository.findByUsername("counselor1")).thenReturn(Optional.of(counselor));
        lenient().when(leadDataScopeService.getCurrentUserScope()).thenReturn(UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SELF)
                .userId(counselor.getId())
                .isCounsellor(true)
                .build());
    }

    @Test
    @DisplayName("Case 1: Lead marked REGISTERED -> navigation allowed (restricted = false)")
    void testCase1_LeadRegistered_NavigationAllowed() {
        lead.setCurrentStatus(registeredStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertFalse(enforcement.isRestricted());
        assertFalse(enforcement.isActionRequired());
        assertNull(enforcement.getReason());
    }

    @Test
    @DisplayName("Case 2: Lead has active FUTURE follow-up -> navigation allowed (restricted = false)")
    void testCase2_LeadWithFutureFollowUp_NavigationAllowed() {
        LocalDate tomorrow = LocalDate.now(BUSINESS_ZONE).plusDays(1);
        LeadFollowUp futureFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(tomorrow.atTime(11, 0))
                .status(FollowUpStatus.UPCOMING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        futureFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId())).thenReturn(List.of(futureFollowUp));

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 3: Lead marked NOT_CONNECTED (and NOT_CONNECTED_1) -> navigation allowed (restricted = false)")
    void testCase3_LeadNotConnected_NavigationAllowed() {
        lead.setCurrentStatus(notConnectedStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);
        assertFalse(enforcement.isRestricted());

        lead.setCurrentStatus(notConnectedSubStatus);
        LeadActionEnforcementDTO subEnforcement = enforcementService.checkActionEnforcement(lead, counselor);
        assertFalse(subEnforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 4: Lead marked BAD -> navigation allowed (restricted = false)")
    void testCase4_LeadBad_NavigationAllowed() {
        lead.setCurrentStatus(badStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 5 & 6: New lead opened -> no qualifying action -> navigation restricted (restricted = true)")
    void testCase5And6_NewLeadNoAction_Restricted() {
        lead.setCurrentStatus(rawStatus);
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId())).thenReturn(List.of());

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertTrue(enforcement.isRestricted());
        assertTrue(enforcement.isActionRequired());
        assertEquals("MANDATORY_LEAD_ACTION", enforcement.getReason());
        assertTrue(enforcement.getAllowedActions().contains("REGISTER"));
        assertTrue(enforcement.getAllowedActions().contains("FOLLOW_UP"));
        assertTrue(enforcement.getAllowedActions().contains("NOT_CONNECTED"));
        assertTrue(enforcement.getAllowedActions().contains("BAD"));
    }

    @Test
    @DisplayName("Case 7: Today's follow-up auto-completed upon open -> lead still requires action (restricted = true)")
    void testCase7_TodayFollowUpOpened_StillRequiresAction() throws Exception {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp todayFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        todayFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(todayFollowUp.getId())).thenReturn(Optional.of(todayFollowUp));
        when(leadFollowUpRepository.save(any(LeadFollowUp.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));

        // When opened, the follow-up list in enforcement check contains this completed follow-up
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId()))
                .thenReturn(List.of(todayFollowUp));

        FollowUpOpenResponseDTO openResponse = followUpService.openFollowUp(todayFollowUp.getId());

        assertEquals(FollowUpStatus.COMPLETED, openResponse.getStatus());
        assertTrue(openResponse.isCompleted());
        assertNotNull(openResponse.getCompletedAt());
        // Crucial requirement 6: lead still requires action!
        assertTrue(openResponse.isLeadActionRequired());
        assertTrue(openResponse.getActionEnforcement().isRestricted());
        assertTrue(openResponse.getActionEnforcement().getMessage().contains("Please update the lead status"));
    }

    @Test
    @DisplayName("Case 8: Today's follow-up auto-completed -> lead transitioned to REGISTERED -> unlocked")
    void testCase8_TodayFollowUpCompletedThenRegistered_Unlocked() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp completedToday = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.COMPLETED)
                .completed(true)
                .completedAt(LocalDateTime.now(BUSINESS_ZONE))
                .assignedTo(counselor)
                .build();
        completedToday.setId(UUID.randomUUID());

        // Now user transitions status to REGISTERED
        lead.setCurrentStatus(registeredStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 9: Today's follow-up auto-completed -> lead transitioned to NOT_CONNECTED -> unlocked")
    void testCase9_TodayFollowUpCompletedThenNotConnected_Unlocked() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp completedToday = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.COMPLETED)
                .completed(true)
                .completedAt(LocalDateTime.now(BUSINESS_ZONE))
                .assignedTo(counselor)
                .build();
        completedToday.setId(UUID.randomUUID());

        // Now user transitions status to NOT_CONNECTED
        lead.setCurrentStatus(notConnectedStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, counselor);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 10: Future follow-up opened -> rejected (cannot auto-complete)")
    void testCase10_FutureFollowUp_CannotAutoComplete() {
        LocalDate tomorrow = LocalDate.now(BUSINESS_ZONE).plusDays(1);
        LeadFollowUp futureFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(tomorrow.atTime(10, 0))
                .status(FollowUpStatus.UPCOMING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        futureFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(futureFollowUp.getId())).thenReturn(Optional.of(futureFollowUp));

        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                followUpService.openFollowUp(futureFollowUp.getId()));

        assertTrue(ex.getMessage().contains("Future follow-ups"));
    }

    @Test
    @DisplayName("Case 11: Past follow-up (MISSED) opened -> rejected (cannot auto-complete)")
    void testCase11_PastFollowUp_CannotAutoComplete() {
        LocalDate yesterday = LocalDate.now(BUSINESS_ZONE).minusDays(1);
        LeadFollowUp pastFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(yesterday.atTime(10, 0))
                .status(FollowUpStatus.MISSED)
                .completed(false)
                .assignedTo(counselor)
                .build();
        pastFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(pastFollowUp.getId())).thenReturn(Optional.of(pastFollowUp));

        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                followUpService.openFollowUp(pastFollowUp.getId()));

        assertTrue(ex.getMessage().contains("Past/missed follow-ups cannot be automatically completed"));
    }

    @Test
    @DisplayName("Case 12: Cancelled follow-up opened -> rejected (cannot auto-complete)")
    void testCase12_CancelledFollowUp_CannotAutoComplete() {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp cancelledFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.CANCELLED)
                .completed(false)
                .assignedTo(counselor)
                .build();
        cancelledFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(cancelledFollowUp.getId())).thenReturn(Optional.of(cancelledFollowUp));

        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                followUpService.openFollowUp(cancelledFollowUp.getId()));

        assertTrue(ex.getMessage().contains("Cancelled follow-ups cannot be completed"));
    }

    @Test
    @DisplayName("Case 13: User opens another user's lead -> not restricted")
    void testCase13_OtherUserLead_NotRestricted() {
        lead.setCurrentStatus(rawStatus);

        // otherCounselor views lead assigned to counselor
        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, otherCounselor);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 14: Admin opens lead -> admin bypass (not restricted)")
    void testCase14_AdminBypass_NotRestricted() {
        lead.setCurrentStatus(rawStatus);

        LeadActionEnforcementDTO enforcement = enforcementService.checkActionEnforcement(lead, admin);

        assertFalse(enforcement.isRestricted());
    }

    @Test
    @DisplayName("Case 17: Double-click follow-up open -> idempotent return without error")
    void testCase17_DoubleClickFollowUp_Idempotent() throws Exception {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LocalDateTime completedAt = LocalDateTime.now(BUSINESS_ZONE);

        LeadFollowUp alreadyCompleted = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.COMPLETED)
                .completed(true)
                .completedAt(completedAt)
                .assignedTo(counselor)
                .build();
        alreadyCompleted.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(alreadyCompleted.getId())).thenReturn(Optional.of(alreadyCompleted));
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId()))
                .thenReturn(List.of(alreadyCompleted));

        // Calling open on already completed follow-up
        FollowUpOpenResponseDTO response = followUpService.openFollowUp(alreadyCompleted.getId());

        assertEquals(FollowUpStatus.COMPLETED, response.getStatus());
        assertTrue(response.isCompleted());
        assertFalse(response.isAutoCompleted());
        assertEquals(completedAt, response.getCompletedAt());
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
    }

    private void mockAuthenticatedUser(User user, UserDataScope scope) throws UnauthorizedException, BadRequestException {
        SecurityContext securityContext = mock(SecurityContext.class);
        Authentication authentication = mock(Authentication.class);
        lenient().when(authentication.isAuthenticated()).thenReturn(true);
        lenient().when(authentication.getName()).thenReturn(user.getUsername());
        lenient().when(authentication.getPrincipal()).thenReturn(user.getUsername());
        lenient().when(securityContext.getAuthentication()).thenReturn(authentication);
        SecurityContextHolder.setContext(securityContext);

        lenient().when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(user));
        lenient().when(leadDataScopeService.getCurrentUserScope()).thenReturn(scope);
    }

    @Test
    @DisplayName("Case 18: Unassigned Admin opens counselor's today follow-up -> NOT marked completed")
    void testCase18_UnassignedAdminOpensFollowUp_NotMarkedCompleted() throws Exception {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp todayFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        todayFollowUp.setId(UUID.randomUUID());

        mockAuthenticatedUser(admin, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SYSTEM)
                .userId(admin.getId())
                .isAdmin(true)
                .build());
        when(leadFollowUpRepository.findById(todayFollowUp.getId())).thenReturn(Optional.of(todayFollowUp));

        FollowUpOpenResponseDTO response = followUpService.openFollowUp(todayFollowUp.getId());

        assertEquals(FollowUpStatus.PENDING, response.getStatus());
        assertFalse(response.isCompleted());
        assertFalse(response.isAutoCompleted());
        assertNull(response.getCompletedAt());
        assertFalse(response.isLeadActionRequired());
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
        verify(leadRepository, never()).save(any(Lead.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Case 19: Unassigned HOD opens counselor's today follow-up -> NOT marked completed")
    void testCase19_UnassignedHodOpensFollowUp_NotMarkedCompleted() throws Exception {
        Role hodRole = Role.builder().name(RoleType.HOD.name()).build();
        User hod = User.builder()
                .firstName("Dept")
                .lastName("Hod")
                .username("hod1")
                .roles(Set.of(hodRole))
                .build();
        hod.setId(UUID.randomUUID());

        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp todayFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        todayFollowUp.setId(UUID.randomUUID());

        mockAuthenticatedUser(hod, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.DEPARTMENT)
                .userId(hod.getId())
                .isHod(true)
                .build());
        when(leadFollowUpRepository.findById(todayFollowUp.getId())).thenReturn(Optional.of(todayFollowUp));

        FollowUpOpenResponseDTO response = followUpService.openFollowUp(todayFollowUp.getId());

        assertEquals(FollowUpStatus.PENDING, response.getStatus());
        assertFalse(response.isCompleted());
        assertFalse(response.isAutoCompleted());
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("Case 20: Unassigned lead and unassigned follow-up opened by Admin -> NOT marked completed")
    void testCase20_UnassignedLeadAndFollowUp_NotMarkedCompleted() throws Exception {
        lead.setAssignedTo(null);
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp unassignedFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(11, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(null)
                .build();
        unassignedFollowUp.setId(UUID.randomUUID());

        mockAuthenticatedUser(admin, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SYSTEM)
                .userId(admin.getId())
                .isAdmin(true)
                .build());
        when(leadFollowUpRepository.findById(unassignedFollowUp.getId())).thenReturn(Optional.of(unassignedFollowUp));

        FollowUpOpenResponseDTO response = followUpService.openFollowUp(unassignedFollowUp.getId());

        assertEquals(FollowUpStatus.PENDING, response.getStatus());
        assertFalse(response.isCompleted());
        assertFalse(response.isAutoCompleted());
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
    }

    @Test
    @DisplayName("Case 21: Follow-up reassigned to otherCounselor -> previous lead owner cannot auto-complete, new assignee can")
    void testCase21_ReassignedFollowUp_OnlyEffectiveAssigneeCompletes() throws Exception {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        // Lead still references counselor, but follow-up is reassigned to otherCounselor
        lead.setAssignedTo(counselor);
        LeadFollowUp reassignedFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(14, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(otherCounselor)
                .build();
        reassignedFollowUp.setId(UUID.randomUUID());

        when(leadFollowUpRepository.findById(reassignedFollowUp.getId())).thenReturn(Optional.of(reassignedFollowUp));

        // 1) counselor (not the follow-up assignee) opens -> NOT marked completed
        FollowUpOpenResponseDTO nonAssigneeResponse = followUpService.openFollowUp(reassignedFollowUp.getId());
        assertEquals(FollowUpStatus.PENDING, nonAssigneeResponse.getStatus());
        assertFalse(nonAssigneeResponse.isCompleted());
        assertFalse(nonAssigneeResponse.isAutoCompleted());
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));

        // 2) otherCounselor (the effective follow-up assignee) opens -> marked COMPLETED
        mockAuthenticatedUser(otherCounselor, UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SELF)
                .userId(otherCounselor.getId())
                .isCounsellor(true)
                .build());
        when(leadFollowUpRepository.save(any(LeadFollowUp.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));

        FollowUpOpenResponseDTO assigneeResponse = followUpService.openFollowUp(reassignedFollowUp.getId());
        assertEquals(FollowUpStatus.COMPLETED, assigneeResponse.getStatus());
        assertTrue(assigneeResponse.isCompleted());
        assertTrue(assigneeResponse.isAutoCompleted());
        assertNotNull(assigneeResponse.getCompletedAt());
    }

    @Test
    @DisplayName("Case 22: Unauthorized user without lead read scope -> throws UnauthorizedException")
    void testCase22_UnauthorizedUserWithoutReadScope_ThrowsUnauthorizedException() throws Exception {
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        LeadFollowUp todayFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(today.atTime(10, 0))
                .status(FollowUpStatus.PENDING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        todayFollowUp.setId(UUID.randomUUID());

        UserDataScope otherScope = UserDataScope.builder()
                .scopeType(UserDataScope.ScopeType.SELF)
                .userId(otherCounselor.getId())
                .isCounsellor(true)
                .build();
        mockAuthenticatedUser(otherCounselor, otherScope);
        when(leadFollowUpRepository.findById(todayFollowUp.getId())).thenReturn(Optional.of(todayFollowUp));
        doThrow(new UnauthorizedException("Access denied: Lead is not assigned to you"))
                .when(leadDataScopeService).validateLeadReadAccess(lead, otherScope);

        assertThrows(UnauthorizedException.class, () -> followUpService.openFollowUp(todayFollowUp.getId()));
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
    }

    @Test
    @DisplayName("Case 23: Missed follow-up auto-resolved when scheduling ONE new future follow-up -> unlocks immediately")
    void testCase23_MissedFollowUpResolvedByOneNewFollowUp_UnlocksImmediately() throws Exception {
        LeadStatus continuousFollowUp = LeadStatus.builder()
                .name("Continuous Follow Up")
                .code("CONTINUOUS_FOLLOW_UP")
                .isFollowUpStatus(true)
                .active(true)
                .build();
        continuousFollowUp.setId(UUID.randomUUID());
        lead.setCurrentStatus(continuousFollowUp);

        LocalDateTime nowIst = LocalDateTime.now(BUSINESS_ZONE);
        LocalDate tomorrow = LocalDate.now(BUSINESS_ZONE).plusDays(1);
        LocalDateTime nextFollowUpTime = tomorrow.atTime(10, 30);

        LeadFollowUp missedFollowUp = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(nowIst.minusDays(2))
                .status(FollowUpStatus.MISSED)
                .completed(false)
                .assignedTo(counselor)
                .build();
        missedFollowUp.setId(UUID.randomUUID());

        List<LeadFollowUp> persistedList = new ArrayList<>();
        persistedList.add(missedFollowUp);

        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadFollowUpRepository.existsActiveFollowUpByLeadId(lead.getId())).thenReturn(false);
        when(leadFollowUpRepository.findMissedFollowUpsByLeadId(lead.getId())).thenReturn(List.of(missedFollowUp));
        when(leadFollowUpRepository.saveAll(anyIterable())).thenAnswer(inv -> inv.getArgument(0));
        when(leadFollowUpRepository.save(any(LeadFollowUp.class))).thenAnswer(inv -> {
            LeadFollowUp saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            if (saved.getCreatedAt() == null) {
                saved.setCreatedAt(LocalDateTime.now(BUSINESS_ZONE));
            }
            persistedList.add(saved);
            return saved;
        });
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId())).thenReturn(persistedList);
        when(leadMapper.toDto(any(LeadFollowUp.class))).thenAnswer(inv -> {
            LeadFollowUp f = inv.getArgument(0);
            return com.app.datadistribution.dto.lead.LeadFollowUpResponse.builder()
                    .id(f.getId())
                    .leadId(lead.getId())
                    .followUpDate(f.getFollowUpDate())
                    .status(f.getStatus())
                    .completed(f.isCompleted())
                    .build();
        });

        com.app.datadistribution.dto.lead.LeadFollowUpRequest request =
                com.app.datadistribution.dto.lead.LeadFollowUpRequest.builder()
                        .leadId(lead.getId())
                        .followUpDate(nextFollowUpTime)
                        .remarks("Scheduled follow-up after missed call")
                        .build();

        com.app.datadistribution.dto.lead.LeadFollowUpResponse response =
                followUpService.createFollowUp(lead.getId(), request);

        assertNotNull(response);
        assertEquals(FollowUpStatus.UPCOMING, response.getStatus());
        assertEquals(FollowUpStatus.MISSED_COMPLETED, missedFollowUp.getStatus());
        assertTrue(missedFollowUp.isCompleted());
        assertNotNull(response.getActionEnforcement());
        assertFalse(response.getActionEnforcement().isRestricted());
        assertFalse(response.getActionEnforcement().isActionRequired());
        assertFalse(Boolean.TRUE.equals(response.getLeadActionRequired()));
        assertEquals(nextFollowUpTime, lead.getNextFollowUpDate());

        // Verify MISSED -> MISSED_COMPLETED saveAll runs before saving the new follow-up, and flush is invoked
        org.mockito.InOrder inOrder = inOrder(leadFollowUpRepository);
        inOrder.verify(leadFollowUpRepository).saveAll(anyIterable());
        inOrder.verify(leadFollowUpRepository).save(any(LeadFollowUp.class));
        inOrder.verify(leadFollowUpRepository).flush();

        // Subsequent GET /api/leads/{id} enforcement evaluation also stays unlocked
        LeadActionEnforcementDTO reloadedEnforcement = enforcementService.checkActionEnforcement(lead, counselor);
        assertFalse(reloadedEnforcement.isRestricted());
        assertFalse(reloadedEnforcement.isActionRequired());
    }

    @Test
    @DisplayName("Case 24: Completed follow-up today unlocks immediately when one new follow-up is scheduled (even at same timestamp)")
    void testCase24_CompletedTodayThenOneNewFollowUp_UnlocksImmediately() {
        LocalDateTime completionTime = LocalDateTime.now(BUSINESS_ZONE);
        LocalDate tomorrow = LocalDate.now(BUSINESS_ZONE).plusDays(1);

        LeadFollowUp completedToday = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(completionTime.minusHours(1))
                .status(FollowUpStatus.COMPLETED)
                .completed(true)
                .completedAt(completionTime)
                .assignedTo(counselor)
                .build();
        completedToday.setId(UUID.randomUUID());

        // 1) Before scheduling a new follow-up: still locked
        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId()))
                .thenReturn(List.of(completedToday));
        LeadActionEnforcementDTO lockedEnforcement = enforcementService.checkActionEnforcement(lead, counselor);
        assertTrue(lockedEnforcement.isRestricted());
        assertTrue(lockedEnforcement.isActionRequired());

        // 2) After scheduling one new follow-up (even with equal createdAt == completedAt): unlocked immediately
        LeadFollowUp newlyScheduled = LeadFollowUp.builder()
                .lead(lead)
                .followUpDate(tomorrow.atTime(10, 30))
                .status(FollowUpStatus.UPCOMING)
                .completed(false)
                .assignedTo(counselor)
                .build();
        newlyScheduled.setId(UUID.randomUUID());
        newlyScheduled.setCreatedAt(completionTime);

        when(leadFollowUpRepository.findByLeadIdOrderByFollowUpDateDesc(lead.getId()))
                .thenReturn(List.of(newlyScheduled, completedToday));
        LeadActionEnforcementDTO unlockedEnforcement = enforcementService.checkActionEnforcement(lead, counselor);
        assertFalse(unlockedEnforcement.isRestricted());
        assertFalse(unlockedEnforcement.isActionRequired());
    }

    @Test
    @DisplayName("Case 25: Duplicate follow-up creation attempt rejected cleanly without double save")
    void testCase25_DuplicateFollowUpSubmission_RejectedWhenActiveExists() {
        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        when(leadFollowUpRepository.existsActiveFollowUpByLeadId(lead.getId())).thenReturn(true);

        com.app.datadistribution.dto.lead.LeadFollowUpRequest request =
                com.app.datadistribution.dto.lead.LeadFollowUpRequest.builder()
                        .leadId(lead.getId())
                        .followUpDate(LocalDateTime.now(BUSINESS_ZONE).plusDays(1))
                        .remarks("Duplicate follow-up click")
                        .build();

        BadRequestException ex = assertThrows(BadRequestException.class, () ->
                followUpService.createFollowUp(lead.getId(), request));
        assertTrue(ex.getMessage().contains("already active"));
        verify(leadFollowUpRepository, never()).save(any(LeadFollowUp.class));
    }
}
