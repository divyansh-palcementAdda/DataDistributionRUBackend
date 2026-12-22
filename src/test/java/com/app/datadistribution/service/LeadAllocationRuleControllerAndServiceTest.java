package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.controller.LeadAllocationRuleController;
import com.app.datadistribution.dto.allocation.AllocationAttemptLogResponse;
import com.app.datadistribution.dto.allocation.AllocationEngineConfigResponse;
import com.app.datadistribution.dto.allocation.AllocationRuleRequest;
import com.app.datadistribution.dto.allocation.AllocationRuleResponse;
import com.app.datadistribution.dto.allocation.UpdateAllocationEngineConfigRequest;
import com.app.datadistribution.entity.*;
import com.app.datadistribution.enums.AllocationAttemptStatus;
import com.app.datadistribution.enums.AllocationFailureReason;
import com.app.datadistribution.enums.AllocationTargetType;
import com.app.datadistribution.enums.RoleType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.repository.*;
import com.app.datadistribution.service.engine.LeadDistributionEngine;
import com.app.datadistribution.service.impl.LeadAllocationRuleEngineServiceImpl;
import com.app.datadistribution.service.impl.LeadAllocationRuleServiceImpl;

@ExtendWith(MockitoExtension.class)
class LeadAllocationRuleControllerAndServiceTest {

    @Mock private LeadAllocationRuleRepository ruleRepository;
    @Mock private LeadAllocationAttemptLogRepository attemptLogRepository;
    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private LeadSourceRepository leadSourceRepository;
    @Mock private GradeRepository gradeRepository;
    @Mock private CourseTypeRepository courseTypeRepository;
    @Mock private StreamRepository streamRepository;
    @Mock private CrmSettingRepository crmSettingRepository;

    private LeadAllocationRuleServiceImpl ruleService;
    private LeadAllocationRuleController controller;

    private User counselor;
    private User inactiveUser;
    private User adminUser;
    private Department admissionsDept;
    private Course mbaCourse;
    private List<LeadAllocationRule> inMemoryRules;
    private AtomicReference<CrmSetting> storedEngineSetting;

    @BeforeEach
    void setUp() {
        ruleService = new LeadAllocationRuleServiceImpl(
                ruleRepository, attemptLogRepository, userRepository, departmentRepository,
                courseRepository, leadSourceRepository, gradeRepository, courseTypeRepository, streamRepository);
        ruleService.setCrmSettingRepository(crmSettingRepository);
        controller = new LeadAllocationRuleController(ruleService);

        inMemoryRules = new ArrayList<>();
        storedEngineSetting = new AtomicReference<>();

        admissionsDept = Department.builder().name("Admissions").code("ADM").active(true).build();
        admissionsDept.setId(UUID.randomUUID());

        counselor = User.builder()
                .username("c1").firstName("Asha").lastName("Rao").email("asha@ru.ac.in")
                .active(true).locked(false)
                .roles(Set.of(Role.builder().name(RoleType.COUNSELOR.name()).build()))
                .departments(Set.of(admissionsDept))
                .build();
        counselor.setId(UUID.randomUUID());

        inactiveUser = User.builder()
                .username("c_inactive").firstName("Inactive").lastName("User").email("in@ru.ac.in")
                .active(false).locked(false)
                .roles(Set.of(Role.builder().name(RoleType.COUNSELOR.name()).build()))
                .build();
        inactiveUser.setId(UUID.randomUUID());

        adminUser = User.builder()
                .username("sysadmin").firstName("Sys").lastName("Admin").email("admin@ru.ac.in")
                .active(true).roles(Set.of(Role.builder().name(RoleType.ADMIN.name()).build()))
                .build();
        adminUser.setId(UUID.randomUUID());

        mbaCourse = Course.builder().courseName("MBA").courseCode("MBA").build();
        mbaCourse.setId(UUID.randomUUID());

        SecurityContext ctx = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);
        lenient().when(auth.isAuthenticated()).thenReturn(true);
        lenient().when(auth.getName()).thenReturn("sysadmin");
        lenient().when(ctx.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(ctx);

        lenient().when(userRepository.findById(counselor.getId())).thenReturn(Optional.of(counselor));
        lenient().when(userRepository.findById(inactiveUser.getId())).thenReturn(Optional.of(inactiveUser));
        lenient().when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));
        lenient().when(departmentRepository.findById(admissionsDept.getId())).thenReturn(Optional.of(admissionsDept));
        lenient().when(courseRepository.findById(mbaCourse.getId())).thenReturn(Optional.of(mbaCourse));

        lenient().when(ruleRepository.findByIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc())
                .thenAnswer(inv -> inMemoryRules.stream().filter(r -> !r.isDeleted()).toList());
        lenient().when(ruleRepository.saveAndFlush(any(LeadAllocationRule.class))).thenAnswer(inv -> {
            LeadAllocationRule r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId(UUID.randomUUID());
                inMemoryRules.add(r);
            }
            return r;
        });
        lenient().when(ruleRepository.findByIdAndIsDeletedFalse(any(UUID.class))).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            return inMemoryRules.stream().filter(r -> !r.isDeleted() && id.equals(r.getId())).findFirst();
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Rule CRUD lifecycle: create, update, priority change, disable/enable, soft-delete")
    void testRuleCrudLifecycle() throws Exception {
        AllocationRuleRequest req = AllocationRuleRequest.builder()
                .ruleName("MBA User Routing")
                .description("Route MBA to Asha")
                .enabled(true)
                .priority(2)
                .targetType(AllocationTargetType.USER)
                .targetUserId(counselor.getId())
                .courseId(mbaCourse.getId())
                .build();

        ResponseEntity<ApiResponse<AllocationRuleResponse>> createResp = controller.createRule(req);
        assertEquals(HttpStatus.CREATED, createResp.getStatusCode());
        AllocationRuleResponse created = createResp.getBody().getData();
        assertNotNull(created.getId());
        assertEquals(2, created.getPriority());
        assertTrue(created.isEnabled());
        assertEquals(counselor.getId(), created.getTargetUserId());
        assertEquals(1, created.getSpecificityCount());

        // Update priority + switch to Department target
        AllocationRuleRequest updateReq = AllocationRuleRequest.builder()
                .ruleName("MBA Admissions Routing")
                .enabled(true)
                .priority(1)
                .targetType(AllocationTargetType.DEPARTMENT)
                .targetDepartmentId(admissionsDept.getId())
                .courseId(mbaCourse.getId())
                .build();
        AllocationRuleResponse updated = controller.updateRule(created.getId(), updateReq).getBody().getData();
        assertEquals(1, updated.getPriority());
        assertEquals(AllocationTargetType.DEPARTMENT, updated.getTargetType());
        assertEquals(admissionsDept.getId(), updated.getTargetDepartmentId());
        assertNull(updated.getTargetUserId());

        // Toggle disable / enable
        AllocationRuleResponse disabled = controller.toggleRule(created.getId(), false).getBody().getData();
        assertFalse(disabled.isEnabled());

        // Paginated listing delegation
        when(ruleRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(inMemoryRules));
        PageResponseDTO<AllocationRuleResponse> page = controller.getRules(
                0, 10, "priority", "ASC", null, null, null, null, null, null, null, null).getBody().getData();
        assertEquals(1, page.getTotalElements());

        // Soft delete
        controller.deleteRule(created.getId());
        assertTrue(inMemoryRules.get(0).isDeleted());
        assertFalse(inMemoryRules.get(0).isEnabled());
    }

    @Test
    @DisplayName("Multi-user across departments and multi-department rules save and serialize cleanly")
    void testMultiUserAndMultiDepartmentRuleCrud() throws Exception {
        Department scienceDept = Department.builder().name("Science Admissions").code("SCI").active(true).build();
        scienceDept.setId(UUID.randomUUID());
        User counselor2 = User.builder()
                .username("c2").firstName("Rohan").lastName("Verma").email("rohan@ru.ac.in")
                .active(true).locked(false)
                .roles(Set.of(Role.builder().name(RoleType.COUNSELOR.name()).build()))
                .departments(Set.of(scienceDept))
                .build();
        counselor2.setId(UUID.randomUUID());
        when(departmentRepository.findById(scienceDept.getId())).thenReturn(Optional.of(scienceDept));
        when(userRepository.findById(counselor2.getId())).thenReturn(Optional.of(counselor2));

        AllocationRuleRequest multiUserReq = AllocationRuleRequest.builder()
                .ruleName("Cross-Dept Multi-User Rule")
                .enabled(true)
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUserIds(List.of(counselor.getId(), counselor2.getId()))
                .courseId(mbaCourse.getId())
                .build();
        AllocationRuleResponse userCreated = controller.createRule(multiUserReq).getBody().getData();
        assertEquals(2, userCreated.getTargetUserIds().size());
        assertEquals(2, userCreated.getTargetUsers().size());
        assertTrue(userCreated.getTargetUserName().contains("Asha Rao"));
        assertTrue(userCreated.getTargetUserName().contains("Rohan Verma"));
        assertNull(userCreated.getTargetUserId());

        AllocationRuleRequest multiDeptReq = AllocationRuleRequest.builder()
                .ruleName("Multi-Department Rule")
                .enabled(true)
                .priority(2)
                .targetType(AllocationTargetType.DEPARTMENT)
                .targetDepartmentIds(List.of(admissionsDept.getId(), scienceDept.getId()))
                .build();
        AllocationRuleResponse deptCreated = controller.createRule(multiDeptReq).getBody().getData();
        assertEquals(2, deptCreated.getTargetDepartmentIds().size());
        assertEquals(2, deptCreated.getTargetDepartments().size());
        assertTrue(deptCreated.getTargetDepartmentName().contains("Admissions"));
        assertTrue(deptCreated.getTargetDepartmentName().contains("Science Admissions"));
        assertNull(deptCreated.getTargetDepartmentId());
    }

    @Test
    @DisplayName("Validation rejects invalid user, inactive user, invalid department, and duplicate condition+priority rules")
    void testRuleValidationRejectsInvalidTargetsAndDuplicates() throws Exception {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());
        when(departmentRepository.findById(missingId)).thenReturn(Optional.empty());

        // Invalid user
        assertThrows(BadRequestException.class, () -> ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Missing User")
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUserId(missingId)
                .build()));

        // Inactive user
        assertThrows(BadRequestException.class, () -> ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Inactive User")
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUserId(inactiveUser.getId())
                .build()));

        // Non-counselor admin user rejected as ineligible target
        assertThrows(BadRequestException.class, () -> ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Admin Target Rejected")
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUserId(adminUser.getId())
                .build()));

        // Invalid department
        assertThrows(BadRequestException.class, () -> ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Missing Dept")
                .priority(1)
                .targetType(AllocationTargetType.DEPARTMENT)
                .targetDepartmentId(missingId)
                .build()));

        // Duplicate condition + priority rejected
        ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Rule One")
                .priority(1)
                .targetType(AllocationTargetType.USER)
                .targetUserId(counselor.getId())
                .courseId(mbaCourse.getId())
                .build());
        assertThrows(BadRequestException.class, () -> ruleService.createRule(AllocationRuleRequest.builder()
                .ruleName("Rule Two")
                .priority(1)
                .targetType(AllocationTargetType.DEPARTMENT)
                .targetDepartmentId(admissionsDept.getId())
                .courseId(mbaCourse.getId())
                .build()));
    }

    @Test
    @DisplayName("Allocation logs filter/CSV export, configuration persistence, and strict @PreAuthorize RBAC checks")
    void testLogsConfigurationAndRbacAnnotations() throws Exception {
        LeadAllocationAttemptLog logRow = LeadAllocationAttemptLog.builder()
                .leadId(UUID.randomUUID())
                .leadCode("LEAD-LOG-1")
                .resultStatus(AllocationAttemptStatus.UNALLOCATED)
                .failureReason(AllocationFailureReason.RAW_DAILY_LIMIT_REACHED)
                .failureDetails("User at 40/40 RAW")
                .skippedUsersCount(1)
                .build();
        logRow.setId(UUID.randomUUID());

        when(attemptLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(logRow)));

        PageResponseDTO<AllocationAttemptLogResponse> logsPage = controller.getAttemptLogs(
                0, 10, "attemptTime", "DESC", null, null, null, null,
                null, null, null, null, null, AllocationAttemptStatus.UNALLOCATED,
                AllocationFailureReason.RAW_DAILY_LIMIT_REACHED).getBody().getData();
        assertEquals(1, logsPage.getTotalElements());
        assertEquals(AllocationFailureReason.RAW_DAILY_LIMIT_REACHED, logsPage.getContent().get(0).getFailureReason());

        ResponseEntity<byte[]> csvResp = controller.exportAttemptLogs(
                null, null, null, null, null, null, null, null, null, null, null);
        String csv = new String(csvResp.getBody());
        assertTrue(csv.contains("LEAD-LOG-1"));
        assertTrue(csv.contains("RAW_DAILY_LIMIT_REACHED"));

        // Configuration always reflects canonical 30/40 limits
        when(crmSettingRepository.findBySettingKeyAndIsDeletedFalse(LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED))
                .thenAnswer(inv -> Optional.ofNullable(storedEngineSetting.get()));
        when(crmSettingRepository.saveAndFlush(any(CrmSetting.class))).thenAnswer(inv -> {
            CrmSetting s = inv.getArgument(0);
            storedEngineSetting.set(s);
            return s;
        });

        AllocationEngineConfigResponse cfg = controller.updateConfiguration(
                UpdateAllocationEngineConfigRequest.builder().rulesEngineEnabled(false).build()).getBody().getData();
        assertFalse(cfg.isRulesEngineEnabled());
        assertEquals(LeadDistributionEngine.DEFAULT_MAX_DAILY_FOLLOWUPS, cfg.getMaxDailyFollowUps());
        assertEquals(LeadDistributionEngine.DEFAULT_MAX_RAW_LEADS, cfg.getMaxCurrentRawLeads());

        // Verify exact dynamic RBAC permissions on every endpoint
        assertPreAuth(LeadAllocationRuleController.class.getMethod("getRules",
                int.class, int.class, String.class, String.class, String.class, Boolean.class,
                AllocationTargetType.class, UUID.class, UUID.class, UUID.class, UUID.class, UUID.class),
                "LEAD_ALLOCATION_RULE_VIEW");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("createRule", AllocationRuleRequest.class),
                "LEAD_ALLOCATION_RULE_CREATE");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("updateRule", UUID.class, AllocationRuleRequest.class),
                "LEAD_ALLOCATION_RULE_UPDATE");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("toggleRule", UUID.class, boolean.class),
                "LEAD_ALLOCATION_RULE_ENABLE_DISABLE");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("deleteRule", UUID.class),
                "LEAD_ALLOCATION_RULE_DELETE");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("getAttemptLogs",
                int.class, int.class, String.class, String.class, java.time.LocalDate.class, java.time.LocalDate.class,
                UUID.class, String.class, UUID.class, UUID.class, UUID.class, UUID.class, UUID.class,
                AllocationAttemptStatus.class, AllocationFailureReason.class),
                "LEAD_ALLOCATION_LOG_VIEW");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("exportAttemptLogs",
                java.time.LocalDate.class, java.time.LocalDate.class, UUID.class, String.class,
                UUID.class, UUID.class, UUID.class, UUID.class, UUID.class,
                AllocationAttemptStatus.class, AllocationFailureReason.class),
                "LEAD_ALLOCATION_LOG_EXPORT");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("getConfiguration"),
                "LEAD_ALLOCATION_CONFIGURATION_VIEW");
        assertPreAuth(LeadAllocationRuleController.class.getMethod("updateConfiguration", UpdateAllocationEngineConfigRequest.class),
                "LEAD_ALLOCATION_CONFIGURATION_UPDATE");
    }

    private void assertPreAuth(java.lang.reflect.Method method, String expectedPermission) {
        PreAuthorize ann = method.getAnnotation(PreAuthorize.class);
        assertNotNull(ann, "Missing @PreAuthorize on " + method.getName());
        assertTrue(ann.value().contains(expectedPermission),
                "Expected permission " + expectedPermission + " on " + method.getName() + " but found " + ann.value());
    }
}
