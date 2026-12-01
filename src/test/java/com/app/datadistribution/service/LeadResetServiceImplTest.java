package com.app.datadistribution.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.app.datadistribution.dto.lead.BulkLeadResetItemResult;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawRequest;
import com.app.datadistribution.dto.lead.BulkLeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResetToRawRequest;
import com.app.datadistribution.dto.lead.LeadResetToRawResponse;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadAssignmentHistory;
import com.app.datadistribution.entity.LeadFeedback;
import com.app.datadistribution.entity.LeadFollowUp;
import com.app.datadistribution.entity.LeadResetAuditLog;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.LeadStatusHistory;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.ActivityType;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.enums.ResetHistoryHandling;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.LeadResetAuditLogRepository;
import com.app.datadistribution.repository.LeadStatusHistoryRepository;
import com.app.datadistribution.repository.LeadStatusRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.dto.UserDataScope;
import com.app.datadistribution.service.impl.LeadResetServiceImpl;
import com.app.datadistribution.service.interfaces.IActivityLogService;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;
import com.app.datadistribution.service.interfaces.ILeadStatusTransitionService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeadResetServiceImplTest {

    @Mock
    private LeadRepository leadRepository;
    @Mock
    private LeadStatusRepository leadStatusRepository;
    @Mock
    private LeadStatusHistoryRepository leadStatusHistoryRepository;
    @Mock
    private LeadResetAuditLogRepository leadResetAuditLogRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ILeadStatusTransitionService leadStatusTransitionService;
    @Mock
    private ILeadDataScopeService leadDataScopeService;
    @Mock
    private IActivityLogService activityLogService;
    @Mock
    private LeadMapper leadMapper;
    @Mock
    private PlatformTransactionManager transactionManager;

    private LeadResetServiceImpl leadResetService;

    private User adminUser;
    private User counselorUser;
    private Department department;
    private LeadStatus rawStatus;
    private LeadStatus notInterestedStatus;
    private LeadStatus badStatus;
    private LeadStatus finallyNotConnectedStatus;
    private LeadStatus interestedStatus;
    private LeadStatus registeredStatus;

    @BeforeEach
    void setUp() throws Exception {
        SecurityContextHolder.clearContext();

        leadResetService = new LeadResetServiceImpl(
                leadRepository,
                leadStatusRepository,
                leadStatusHistoryRepository,
                leadResetAuditLogRepository,
                userRepository,
                leadStatusTransitionService,
                leadDataScopeService,
                activityLogService,
                leadMapper,
                transactionManager
        );

        department = Department.builder().name("Admissions").code("ADM").build();
        department.setId(UUID.randomUUID());

        adminUser = User.builder().username("admin1").active(true).build();
        adminUser.setId(UUID.randomUUID());

        counselorUser = User.builder().username("counselor1").active(true).build();
        counselorUser.setId(UUID.randomUUID());

        rawStatus = LeadStatus.builder().name("Raw").code("RAW").active(true).build();
        rawStatus.setId(UUID.randomUUID());

        notInterestedStatus = LeadStatus.builder().name("Not Interested").code("NOT_INTERESTED").active(true).build();
        notInterestedStatus.setId(UUID.randomUUID());

        badStatus = LeadStatus.builder().name("Bad").code("BAD").active(true).build();
        badStatus.setId(UUID.randomUUID());

        finallyNotConnectedStatus = LeadStatus.builder().name("Finally Not Connected").code("FINALLY_NOT_CONNECTED").active(true).build();
        finallyNotConnectedStatus.setId(UUID.randomUUID());

        interestedStatus = LeadStatus.builder().name("Interested").code("INTERESTED").active(true).build();
        interestedStatus.setId(UUID.randomUUID());

        registeredStatus = LeadStatus.builder().name("Registered").code("REGISTERED").active(true).build();
        registeredStatus.setId(UUID.randomUUID());

        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(adminUser));
        when(leadStatusRepository.findByCodeIgnoreCase("RAW")).thenReturn(Optional.of(rawStatus));
        when(leadDataScopeService.getCurrentUserScope()).thenReturn(
                UserDataScope.builder().scopeType(UserDataScope.ScopeType.SYSTEM).userId(adminUser.getId()).build()
        );
        when(leadRepository.save(any(Lead.class))).thenAnswer(inv -> inv.getArgument(0));
        when(leadResetAuditLogRepository.save(any(LeadResetAuditLog.class))).thenAnswer(inv -> {
            LeadResetAuditLog log = inv.getArgument(0);
            if (log.getId() == null) log.setId(UUID.randomUUID());
            return log;
        });
        when(leadMapper.toDto(any(Lead.class))).thenAnswer(inv -> {
            Lead l = inv.getArgument(0);
            return LeadResponse.builder().id(l.getId()).leadCode(l.getLeadCode()).fullName(l.getFullName()).build();
        });

        TransactionStatus txStatus = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any())).thenReturn(txStatus);

        setAuthorities(PermissionType.LEAD_RESET_TO_RAW.name(), PermissionType.LEAD_STATUS_HISTORY_CLEAR.name());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuthorities(String... authorities) {
        List<SimpleGrantedAuthority> granted = new ArrayList<>();
        for (String a : authorities) {
            granted.add(new SimpleGrantedAuthority(a));
        }
        Authentication auth = new UsernamePasswordAuthenticationToken("admin1", "pwd", granted);
        SecurityContext sc = SecurityContextHolder.createEmptyContext();
        sc.setAuthentication(auth);
        SecurityContextHolder.setContext(sc);
    }

    private Lead buildLead(String code, LeadStatus status) {
        Lead lead = Lead.builder()
                .leadCode(code)
                .fullName("Student " + code)
                .phoneNumber("9999999999")
                .currentStatus(status)
                .assignedTo(counselorUser)
                .department(department)
                .remarks("Important call note")
                .statusHistories(new ArrayList<>(List.of(
                        LeadStatusHistory.builder().newStatus(status).feedback("Prev hist").build()
                )))
                .assignmentHistories(new ArrayList<>(List.of(
                        LeadAssignmentHistory.builder().newAssignedUser(counselorUser).remarks("Assigned").build()
                )))
                .feedbacks(new ArrayList<>(List.of(
                        LeadFeedback.builder().feedback("Customer asked callback later").build()
                )))
                .followUps(new ArrayList<>(List.of(
                        LeadFollowUp.builder().remarks("Follow up record").build()
                )))
                .active(true)
                .build();
        lead.setId(UUID.randomUUID());
        return lead;
    }

    // =========================================================================
    // INDIVIDUAL LEAD RESET TESTS
    // =========================================================================

    @Test
    @DisplayName("Individual 1: Eligible NOT_INTERESTED lead with PRESERVE retains history and appends transition to RAW")
    void testIndividualReset_PreserveHistory_Success() throws Exception {
        Lead lead = buildLead("LEAD-101", notInterestedStatus);
        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        when(leadStatusTransitionService.executeStatusTransition(eq(lead), eq(rawStatus), eq(adminUser), anyString()))
                .thenAnswer(inv -> {
                    Lead l = inv.getArgument(0);
                    l.setCurrentStatus(rawStatus);
                    l.getStatusHistories().add(LeadStatusHistory.builder()
                            .lead(l).previousStatus(notInterestedStatus).newStatus(rawStatus)
                            .changedByUser(adminUser).feedback(inv.getArgument(3)).build());
                    return l;
                });

        LeadResetToRawRequest req = LeadResetToRawRequest.builder()
                .historyHandling(ResetHistoryHandling.PRESERVE)
                .reason("Re-open for new admission cycle")
                .build();

        LeadResetToRawResponse resp = leadResetService.resetLeadToRaw(lead.getId(), req);

        assertEquals("Raw", resp.getResultingStatus());
        assertEquals("RAW", resp.getResultingStatusCode());
        assertEquals("Not Interested", resp.getPreviousStatus());
        assertEquals("NOT_INTERESTED", resp.getPreviousStatusCode());
        assertEquals("PRESERVE_HISTORY", resp.getHistoryHandling());
        assertEquals(0, resp.getClearedHistoryCount());
        assertNotNull(resp.getAuditLogId());
        assertEquals(2, lead.getStatusHistories().size());

        verify(leadStatusHistoryRepository, never()).deleteByLeadId(any());
        verify(leadStatusTransitionService).executeStatusTransition(eq(lead), eq(rawStatus), eq(adminUser), eq("Re-open for new admission cycle"));

        ArgumentCaptor<LeadResetAuditLog> auditCaptor = ArgumentCaptor.forClass(LeadResetAuditLog.class);
        verify(leadResetAuditLogRepository).save(auditCaptor.capture());
        LeadResetAuditLog audit = auditCaptor.getValue();
        assertEquals(lead.getId(), audit.getLeadId());
        assertEquals("NOT_INTERESTED", audit.getPreviousStatusCode());
        assertEquals("RAW", audit.getNewStatusCode());
        assertEquals(adminUser.getId(), audit.getActingAdminId());
        assertEquals("RESET_TO_RAW", audit.getOperationType());
        assertEquals("PRESERVE_HISTORY", audit.getHistoryHandling());

        verify(activityLogService).logActivity(eq(ActivityType.LEAD_RESET_TO_RAW), anyString(), anyString(), eq("admin1"));
    }

    @Test
    @DisplayName("Individual 2: Eligible BAD lead with CLEAR removes only status histories while preserving assignments, notes & follow-ups")
    void testIndividualReset_ClearHistory_PreservesUnrelatedEntities() throws Exception {
        Lead lead = buildLead("LEAD-102", badStatus);
        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        when(leadStatusHistoryRepository.deleteByLeadId(lead.getId())).thenReturn(3);

        LeadResetToRawRequest req = LeadResetToRawRequest.builder()
                .historyHandling(ResetHistoryHandling.CLEAR)
                .reason("Mistakenly marked Bad")
                .build();

        LeadResetToRawResponse resp = leadResetService.resetLeadToRaw(lead.getId(), req);

        assertEquals("Raw", resp.getResultingStatus());
        assertEquals("BAD", resp.getPreviousStatusCode());
        assertEquals("CLEAR_HISTORY", resp.getHistoryHandling());
        assertEquals(3, resp.getClearedHistoryCount());
        assertEquals(0, lead.getStatusHistories().size());

        // Verify lead ownership, assignments, notes, follow-ups untouched
        assertEquals(counselorUser, lead.getAssignedTo());
        assertEquals(1, lead.getAssignmentHistories().size());
        assertEquals(1, lead.getFeedbacks().size());
        assertEquals(1, lead.getFollowUps().size());
        assertEquals("Important call note", lead.getRemarks());

        verify(leadStatusHistoryRepository).deleteByLeadId(lead.getId());
        verify(leadStatusTransitionService, never()).executeStatusTransition(any(), any(), any(), any());

        ArgumentCaptor<LeadResetAuditLog> auditCaptor = ArgumentCaptor.forClass(LeadResetAuditLog.class);
        verify(leadResetAuditLogRepository).save(auditCaptor.capture());
        assertEquals("CLEAR_HISTORY", auditCaptor.getValue().getHistoryHandling());
        assertEquals("RESET_TO_RAW", auditCaptor.getValue().getOperationType());
        assertEquals(3, auditCaptor.getValue().getClearedHistoryCount());
    }

    @Test
    @DisplayName("Individual 3: Ineligible lead status (INTERESTED / REGISTERED / RAW) is rejected")
    void testIndividualReset_IneligibleStatus_ThrowsBadRequest() {
        Lead interestedLead = buildLead("LEAD-103", interestedStatus);
        Lead regLead = buildLead("LEAD-104", registeredStatus);
        Lead rawLead = buildLead("LEAD-105", rawStatus);

        when(leadRepository.findByIdForUpdate(interestedLead.getId())).thenReturn(Optional.of(interestedLead));
        when(leadRepository.findByIdForUpdate(regLead.getId())).thenReturn(Optional.of(regLead));
        when(leadRepository.findByIdForUpdate(rawLead.getId())).thenReturn(Optional.of(rawLead));

        LeadResetToRawRequest req = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.PRESERVE).build();

        assertThrows(BadRequestException.class, () -> leadResetService.resetLeadToRaw(interestedLead.getId(), req));
        assertThrows(BadRequestException.class, () -> leadResetService.resetLeadToRaw(regLead.getId(), req));
        assertThrows(BadRequestException.class, () -> leadResetService.resetLeadToRaw(rawLead.getId(), req));
        verify(leadResetAuditLogRepository, never()).save(any());
    }

    @Test
    @DisplayName("Individual 4: Missing lead throws ResourcesNotFoundException")
    void testIndividualReset_MissingLead_ThrowsNotFound() {
        UUID missingId = UUID.randomUUID();
        when(leadRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());

        LeadResetToRawRequest req = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.PRESERVE).build();
        assertThrows(ResourcesNotFoundException.class, () -> leadResetService.resetLeadToRaw(missingId, req));
    }

    @Test
    @DisplayName("Individual 5: User without LEAD_RESET_TO_RAW is denied even if they hold ROLE_ADMIN")
    void testIndividualReset_MissingResetPermission_ThrowsAccessDenied() {
        // Fine-grained permission LEAD_READ + ROLE_ADMIN, but missing LEAD_RESET_TO_RAW
        setAuthorities("ROLE_ADMIN", PermissionType.LEAD_READ.name());
        Lead lead = buildLead("LEAD-106", finallyNotConnectedStatus);
        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));

        LeadResetToRawRequest req = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.PRESERVE).build();
        assertThrows(AccessDeniedException.class, () -> leadResetService.resetLeadToRaw(lead.getId(), req));
        verify(leadRepository, never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("Individual 6: User with LEAD_RESET_TO_RAW only can PRESERVE but cannot CLEAR")
    void testIndividualReset_ResetOnlyPermission_AllowsPreserveDeniesClear() throws Exception {
        setAuthorities(PermissionType.LEAD_RESET_TO_RAW.name());
        Lead lead = buildLead("LEAD-107", finallyNotConnectedStatus);
        when(leadRepository.findByIdForUpdate(lead.getId())).thenReturn(Optional.of(lead));
        when(leadStatusTransitionService.executeStatusTransition(eq(lead), eq(rawStatus), eq(adminUser), anyString()))
                .thenReturn(lead);

        LeadResetToRawRequest clearReq = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.CLEAR).build();
        assertThrows(AccessDeniedException.class, () -> leadResetService.resetLeadToRaw(lead.getId(), clearReq));

        LeadResetToRawRequest preserveReq = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.PRESERVE).build();
        LeadResetToRawResponse resp = leadResetService.resetLeadToRaw(lead.getId(), preserveReq);
        assertEquals("PRESERVE_HISTORY", resp.getHistoryHandling());
    }

    @Test
    @DisplayName("Individual 8: Concurrent status change detected under pessimistic lock rejects reset")
    void testIndividualReset_ConcurrentStatusChange_RejectedAfterLock() {
        // Lead was NOT_INTERESTED when page opened, but changed to RAW by another admin before lock acquired
        Lead concurrentLead = buildLead("LEAD-108", rawStatus);
        when(leadRepository.findByIdForUpdate(concurrentLead.getId())).thenReturn(Optional.of(concurrentLead));

        LeadResetToRawRequest req = LeadResetToRawRequest.builder().historyHandling(ResetHistoryHandling.PRESERVE).build();
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> leadResetService.resetLeadToRaw(concurrentLead.getId(), req));
        assertTrue(ex.getMessage().contains("not eligible for Reset to RAW"));
    }

    // =========================================================================
    // BULK LEAD RESET TESTS
    // =========================================================================

    @Test
    @DisplayName("Bulk 10-13: Mixed eligible, ineligible, duplicate, and missing lead IDs return accurate per-lead results")
    void testBulkReset_MixedDuplicateMissing_PartialSuccess() throws Exception {
        Lead eligible1 = buildLead("LEAD-B1", notInterestedStatus);
        Lead eligible2 = buildLead("LEAD-B2", finallyNotConnectedStatus);
        Lead ineligible = buildLead("LEAD-B3", interestedStatus);
        UUID missingId = UUID.randomUUID();

        when(leadRepository.findByIdForUpdate(eligible1.getId())).thenReturn(Optional.of(eligible1));
        when(leadRepository.findByIdForUpdate(eligible2.getId())).thenReturn(Optional.of(eligible2));
        when(leadRepository.findByIdForUpdate(ineligible.getId())).thenReturn(Optional.of(ineligible));
        when(leadRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());

        when(leadStatusTransitionService.executeStatusTransition(any(), eq(rawStatus), eq(adminUser), anyString()))
                .thenAnswer(inv -> {
                    Lead l = inv.getArgument(0);
                    l.setCurrentStatus(rawStatus);
                    return l;
                });

        // Include duplicate eligible1.getId()
        BulkLeadResetToRawRequest req = BulkLeadResetToRawRequest.builder()
                .leadIds(List.of(eligible1.getId(), ineligible.getId(), eligible1.getId(), missingId, eligible2.getId()))
                .historyHandling(ResetHistoryHandling.PRESERVE)
                .reason("Quarterly recycle")
                .build();

        BulkLeadResetToRawResponse resp = leadResetService.bulkResetLeadsToRaw(req);

        assertNotNull(resp.getBatchId());
        assertEquals(5, resp.getTotalRequested());
        assertEquals(2, resp.getSuccessfulCount());
        assertEquals(2, resp.getSkippedCount()); // 1 ineligible + 1 duplicate
        assertEquals(1, resp.getFailedCount());  // 1 missing
        assertEquals("PRESERVE_HISTORY", resp.getHistoryHandling());
        assertEquals(5, resp.getResults().size());

        // Verify duplicate ID was only processed ONCE
        verify(leadRepository, times(1)).findByIdForUpdate(eligible1.getId());
        verify(leadResetAuditLogRepository, times(2)).save(any(LeadResetAuditLog.class));

        BulkLeadResetItemResult dupResult = resp.getResults().get(2);
        assertEquals("SKIPPED", dupResult.getOutcome());
        assertTrue(dupResult.getFailureReason().contains("Duplicate"));

        BulkLeadResetItemResult missingResult = resp.getResults().get(3);
        assertEquals("FAILED", missingResult.getOutcome());
    }

    @Test
    @DisplayName("Bulk 15: Bulk clear-history clears status histories for all eligible leads and preserves unrelated data")
    void testBulkReset_ClearHistory_Success() throws Exception {
        Lead l1 = buildLead("LEAD-C1", badStatus);
        Lead l2 = buildLead("LEAD-C2", notInterestedStatus);

        when(leadRepository.findByIdForUpdate(l1.getId())).thenReturn(Optional.of(l1));
        when(leadRepository.findByIdForUpdate(l2.getId())).thenReturn(Optional.of(l2));
        when(leadStatusHistoryRepository.deleteByLeadId(l1.getId())).thenReturn(2);
        when(leadStatusHistoryRepository.deleteByLeadId(l2.getId())).thenReturn(4);

        BulkLeadResetToRawRequest req = BulkLeadResetToRawRequest.builder()
                .leadIds(List.of(l1.getId(), l2.getId()))
                .historyHandling(ResetHistoryHandling.CLEAR)
                .build();

        BulkLeadResetToRawResponse resp = leadResetService.bulkResetLeadsToRaw(req);

        assertEquals(2, resp.getSuccessfulCount());
        assertEquals(0, resp.getFailedCount());
        assertEquals(0, resp.getSkippedCount());
        assertEquals("CLEAR_HISTORY", resp.getHistoryHandling());
        assertEquals(2, resp.getResults().get(0).getClearedHistoryCount());
        assertEquals(4, resp.getResults().get(1).getClearedHistoryCount());

        verify(leadStatusHistoryRepository).deleteByLeadId(l1.getId());
        verify(leadStatusHistoryRepository).deleteByLeadId(l2.getId());
        assertEquals(counselorUser, l1.getAssignedTo());
        assertEquals(1, l1.getFollowUps().size());
    }

    @Test
    @DisplayName("Bulk 16: User lacking LEAD_RESET_TO_RAW or LEAD_STATUS_HISTORY_CLEAR is rejected upfront")
    void testBulkReset_MissingPermissions_ThrowsAccessDenied() {
        setAuthorities(PermissionType.LEAD_RESET_TO_RAW.name());
        BulkLeadResetToRawRequest req = BulkLeadResetToRawRequest.builder()
                .leadIds(List.of(UUID.randomUUID()))
                .historyHandling(ResetHistoryHandling.CLEAR)
                .build();

        assertThrows(AccessDeniedException.class, () -> leadResetService.bulkResetLeadsToRaw(req));
        verify(leadRepository, never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("Bulk 17: Partial failure isolates exception to failing lead while completing others")
    void testBulkReset_OneLeadThrowsRuntimeError_RemainingLeadsSucceed() throws Exception {
        Lead l1 = buildLead("LEAD-P1", badStatus);
        Lead l2 = buildLead("LEAD-P2", notInterestedStatus);

        when(leadRepository.findByIdForUpdate(l1.getId())).thenThrow(new RuntimeException("Simulated DB timeout"));
        when(leadRepository.findByIdForUpdate(l2.getId())).thenReturn(Optional.of(l2));
        when(leadStatusTransitionService.executeStatusTransition(eq(l2), eq(rawStatus), eq(adminUser), anyString()))
                .thenReturn(l2);

        BulkLeadResetToRawRequest req = BulkLeadResetToRawRequest.builder()
                .leadIds(List.of(l1.getId(), l2.getId()))
                .historyHandling(ResetHistoryHandling.PRESERVE)
                .build();

        BulkLeadResetToRawResponse resp = leadResetService.bulkResetLeadsToRaw(req);

        assertEquals(2, resp.getTotalRequested());
        assertEquals(1, resp.getFailedCount());
        assertEquals(1, resp.getSuccessfulCount());
        assertEquals("FAILED", resp.getResults().get(0).getOutcome());
        assertEquals("SUCCESS", resp.getResults().get(1).getOutcome());
    }
}
