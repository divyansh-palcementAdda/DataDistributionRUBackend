package com.app.datadistribution.config;

import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Department;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.enums.RoleType;
import com.app.datadistribution.repository.DepartmentRepository;
import com.app.datadistribution.repository.PermissionRepository;
import com.app.datadistribution.repository.RoleRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.enums.SentimentCategory;
import com.app.datadistribution.repository.LeadStatusRepository;
import com.app.datadistribution.repository.LeadStatusSentimentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class DatabaseSeeder implements CommandLineRunner {
	
	
//	RAW
//	├── CONNECTED
//	│   ├── INTERESTED
//	│   │   ├── FORM_FOLLOW_UP
//	│   │   │   ├── REGISTERED
//	│   │   │   ├── FORM_NOT_INTERESTED
//	│   │   │   └── CONTINUOUS_FORM_FOLLOW_UP
//	│   │   │
//	│   │   └── COUNSELING_FOLLOW_UP
//	│   │       └── CONTINUOUS_FOLLOW_UP
//	│   │           ├── INTERESTED_FOLLOW_UP
//	│   │           │   └── GO_TO_FORM_FOLLOW_UP
//	│   │           └── COUNSELING_NOT_INTERESTED
//	│   │
//	│   ├── BAD
//	│   └── NOT_INTERESTED
//	│
//	└── NOT_CONNECTED
//	    ├── NOT_CONNECTED_1
//	    ├── NOT_CONNECTED_2
//	    ├── NOT_CONNECTED_3
//	    └── FINALLY_NOT_CONNECTED
//	
//	
	

	private final PermissionRepository permissionRepository;
	private final RoleRepository roleRepository;
	private final UserRepository userRepository;
	private final DepartmentRepository departmentRepository;
	private final PasswordEncoder passwordEncoder;
	private final LeadStatusSentimentRepository leadStatusSentimentRepository;
	private final LeadStatusRepository leadStatusRepository;
	private final com.app.datadistribution.repository.BoardRepository boardRepository;
	private final com.app.datadistribution.repository.GradeRepository gradeRepository;
	private final com.app.datadistribution.repository.DashboardCardRepository dashboardCardRepository;
	private final com.app.datadistribution.service.interfaces.IDashboardCardPermissionService dashboardCardPermissionService;
	private final com.app.datadistribution.repository.LeadSourceRepository leadSourceRepository;
	private final com.app.datadistribution.repository.ProgramRepository programRepository;
	private final com.app.datadistribution.repository.CourseRepository courseRepository;
	private final com.app.datadistribution.repository.CrmSettingRepository crmSettingRepository;
	private final com.app.datadistribution.entity.LeadSource leadSourceEntityHelper = null;
	private final jakarta.persistence.EntityManager entityManager;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private com.app.datadistribution.repository.DataCenterStageFieldConfigRepository dataCenterStageFieldConfigRepository;

	@org.springframework.beans.factory.annotation.Autowired(required = false)
	private com.app.datadistribution.repository.DataCenterStageDistributionConfigRepository dataCenterStageDistributionConfigRepository;

	public void setDataCenterStageFieldConfigRepository(
			com.app.datadistribution.repository.DataCenterStageFieldConfigRepository repo) {
		this.dataCenterStageFieldConfigRepository = repo;
	}

	public void setDataCenterStageDistributionConfigRepository(
			com.app.datadistribution.repository.DataCenterStageDistributionConfigRepository repo) {
		this.dataCenterStageDistributionConfigRepository = repo;
	}

	@org.springframework.beans.factory.annotation.Value("${app.seed.default-superadmin-password:Admin@123}")
	private String defaultSuperAdminPassword;

	@org.springframework.beans.factory.annotation.Value("${app.seed.default-admin-password:Admin@123}")
	private String defaultAdminPassword;

	@org.springframework.beans.factory.annotation.Value("${app.seed.default-hod-password:Hod@123}")
	private String defaultHodPassword;

	@org.springframework.beans.factory.annotation.Value("${app.seed.default-counselor-password:Counselor@123}")
	private String defaultCounselorPassword;

	@Override
	@Transactional
	public void run(String... args) {
		log.info("Database seeding started...");
		seedPermissions();
		seedRoles();
		seedDepartments();
		migrateLegacyUserRoleToCounselor();
		seedUsers();
		seedLeadStatuses();
		seedLeadSources();
		seedBoards();
//		seedGrades();
		seedPrograms();
		backfillLeadPrograms();
		backfillLeadCourseTypes();
		migrateCourseWhatsAppGlobalTemplatesSchema();
		backfillMultiConditionAllocationRules();
		cleanupActiveFollowUpsForRegisteredLeads();
		seedDashboardCards();
		seedCrmSettings();
		seedDataCenterStageFieldConfigs();
		seedDataCenterDistributionConfigs();
		log.info("Database seeding completed successfully!");
	}

	private void seedPermissions() {
		for (PermissionType type : PermissionType.values()) {
			String name = type.name();
			PermissionMetadataRegistry.PermissionMetadata meta = PermissionMetadataRegistry.getMetadata(type);
			if (meta == null) {
				throw new IllegalStateException("Permission " + name + " has no metadata defined in PermissionMetadataRegistry!");
			}

			Optional<Permission> existingOpt = permissionRepository.findByName(name);
			if (existingOpt.isPresent()) {
				Permission p = existingOpt.get();
				boolean modified = false;
				if (p.getCode() == null || !p.getCode().equals(meta.getCode())) {
					p.setCode(meta.getCode());
					modified = true;
				}
				if (p.getEntity() == null || p.getEntity() != meta.getEntity()) {
					p.setEntity(meta.getEntity());
					modified = true;
				}
				if (p.getPermissionGroup() == null || p.getPermissionGroup() != meta.getPermissionGroup()) {
					p.setPermissionGroup(meta.getPermissionGroup());
					modified = true;
				}
				if (p.getPermissionType() == null || p.getPermissionType() != meta.getPermissionType()) {
					p.setPermissionType(meta.getPermissionType());
					modified = true;
				}
				if (meta.getFieldKey() != null && (p.getFieldKey() == null || !p.getFieldKey().equals(meta.getFieldKey()))) {
					p.setFieldKey(meta.getFieldKey());
					modified = true;
				}
				if (meta.getFieldLabel() != null && (p.getFieldLabel() == null || !p.getFieldLabel().equals(meta.getFieldLabel()))) {
					p.setFieldLabel(meta.getFieldLabel());
					modified = true;
				}
				if (meta.getFieldGroup() != null && (p.getFieldGroup() == null || !p.getFieldGroup().equals(meta.getFieldGroup()))) {
					p.setFieldGroup(meta.getFieldGroup());
					modified = true;
				}
				if (meta.getDisplayOrder() != null && (p.getDisplayOrder() == null || !p.getDisplayOrder().equals(meta.getDisplayOrder()))) {
					p.setDisplayOrder(meta.getDisplayOrder());
					modified = true;
				}
				if (p.getDescription() == null || p.getDescription().startsWith("Dynamic permission for")) {
					p.setDescription(meta.getDescription());
					modified = true;
				}
				if (modified) {
					permissionRepository.save(p);
				}
			} else {
				Permission permission = Permission.builder()
						.name(name)
						.code(meta.getCode())
						.description(meta.getDescription())
						.entity(meta.getEntity())
						.permissionGroup(meta.getPermissionGroup())
						.permissionType(meta.getPermissionType())
						.fieldKey(meta.getFieldKey())
						.fieldLabel(meta.getFieldLabel())
						.fieldGroup(meta.getFieldGroup())
						.displayOrder(meta.getDisplayOrder())
						.active(true)
						.build();
				permissionRepository.save(permission);
				log.info("Seeded permission: {}", name);
			}
		}

		// Auto-migrate any existing legacy, dynamic, or unmapped permissions in database
		for (Permission p : permissionRepository.findAllByIsDeletedFalse()) {
			String pName = p.getName() != null ? p.getName().trim().toUpperCase() : "";
			boolean mod = false;

			// 1. Explicit mappings for known legacy/custom permissions
			if ("SETTINGS".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.SYSTEM);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.VIEW);
				if (p.getDescription() == null) p.setDescription("Access System Settings");
				mod = true;
			} else if ("SETTINGS_USER_MANAGEMENT".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.USER);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.MANAGE);
				if (p.getDescription() == null) p.setDescription("Settings - User Management");
				mod = true;
			} else if ("SETTINGS_NOTIFICATIONS".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.SYSTEM);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.MANAGE);
				if (p.getDescription() == null) p.setDescription("Settings - Notifications");
				mod = true;
			} else if ("SETTINGS_PROJECT_CONFIGURATION".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.SYSTEM);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.MANAGE);
				if (p.getDescription() == null) p.setDescription("Settings - Project Configuration");
				mod = true;
			} else if ("SETTINGS_ROLES_AND_PERMISSIONS".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.ROLE);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.MANAGE);
				if (p.getDescription() == null) p.setDescription("Settings - Roles & Permissions");
				mod = true;
			} else if ("DATA_AVAILED_COLUMN_VIEW".equals(pName) || "DATA_ALLOTTED_COLUMN_VIEW".equals(pName) || "DATA_UNALLOTTED_COLUMN_VIEW".equals(pName)) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.DATA_SEGREGATION);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.GENERAL_SYSTEM);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.VIEW);
				if (p.getDescription() == null) p.setDescription("View Data Segregation Column: " + pName);
				mod = true;
			} else if (pName.startsWith("DASHBOARD_CARD_")) {
				p.setEntity(com.app.datadistribution.enums.PermissionEntity.DASHBOARD);
				p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.GENERAL_SYSTEM);
				p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.VIEW);
				mod = true;
			}

			// 2. Fallback smart auto-inference for any remaining unmapped attributes
			if (p.getEntity() == null) {
				if (pName.contains("USER")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.USER);
				else if (pName.contains("ROLE")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.ROLE);
				else if (pName.contains("LEAD")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.LEAD);
				else if (pName.contains("COURSE")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.COURSE);
				else if (pName.contains("PROGRAM")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.PROGRAM);
				else if (pName.contains("DEPARTMENT")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.DEPARTMENT);
				else if (pName.contains("FEEDBACK")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.FEEDBACK);
				else if (pName.contains("FOLLOWUP") || pName.contains("FOLLOW_UP")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.FOLLOW_UP);
				else if (pName.contains("DASHBOARD")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.DASHBOARD);
				else if (pName.contains("SEGREGATION") || pName.startsWith("DATA_")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.DATA_SEGREGATION);
				else if (pName.contains("EMAIL")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.EMAIL);
				else if (pName.contains("BOARD")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.BOARD);
				else if (pName.contains("STREAM")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.STREAM);
				else if (pName.contains("GRADE")) p.setEntity(com.app.datadistribution.enums.PermissionEntity.GRADE);
				else p.setEntity(com.app.datadistribution.enums.PermissionEntity.SYSTEM);
				mod = true;
			}
			if (p.getPermissionGroup() == null) {
				if (pName.startsWith("LEAD_FIELD_")) p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.LEAD_FIELD);
				else if (pName.startsWith("SETTINGS_") || "SETTINGS".equals(pName)) p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.SYSTEM_CONFIG);
				else p.setPermissionGroup(com.app.datadistribution.enums.PermissionGroup.GENERAL_SYSTEM);
				mod = true;
			}
			if (p.getPermissionType() == null) {
				if (pName.endsWith("_READ") || pName.endsWith("_VIEW") || pName.contains("VIEW") || pName.contains("READ")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.VIEW);
				} else if (pName.endsWith("_WRITE") || pName.endsWith("_UPDATE") || pName.endsWith("_EDIT")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.UPDATE);
				} else if (pName.endsWith("_CREATE")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.CREATE);
				} else if (pName.endsWith("_DELETE")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.DELETE);
				} else if (pName.endsWith("_MANAGE")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.MANAGE);
				} else if (pName.endsWith("_ASSIGN")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.ASSIGN);
				} else if (pName.endsWith("_UPLOAD")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.UPLOAD);
				} else if (pName.endsWith("_EXPORT")) {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.EXPORT);
				} else {
					p.setPermissionType(com.app.datadistribution.enums.PermissionOperationType.VIEW);
				}
				mod = true;
			}
			if (p.getCode() == null) {
				p.setCode(pName);
				mod = true;
			}
			if (p.getPermissionGroup() == com.app.datadistribution.enums.PermissionGroup.LEAD_FIELD || p.getPermissionGroup() == com.app.datadistribution.enums.PermissionGroup.INFO_PANEL_FIELD) {
				if (p.getFieldKey() == null) {
					p.setFieldKey(pName.replace("LEAD_FIELD_", "").replace("INFO_PANEL_FIELD_", "").replace("_READ", "").replace("_WRITE", "").toLowerCase());
					mod = true;
				}
				if (p.getFieldGroup() == null) {
					p.setFieldGroup(p.getPermissionGroup() == com.app.datadistribution.enums.PermissionGroup.INFO_PANEL_FIELD ? "Course Information" : "Other Information");
					mod = true;
				}
				if (p.getFieldLabel() == null) {
					p.setFieldLabel(p.getFieldKey());
					mod = true;
				}
			}
			if (mod) {
				permissionRepository.save(p);
				log.info("Auto-migrated legacy/unmapped permission: {}", pName);
			}
		}

		List<Permission> unmapped = permissionRepository.findAllByIsDeletedFalse().stream()
				.filter(p -> p.getEntity() == null
						|| p.getPermissionGroup() == null
						|| p.getPermissionType() == null
						|| ((p.getPermissionGroup() == com.app.datadistribution.enums.PermissionGroup.LEAD_FIELD || p.getPermissionGroup() == com.app.datadistribution.enums.PermissionGroup.INFO_PANEL_FIELD)
							&& (p.getFieldKey() == null || p.getFieldGroup() == null)))
				.toList();

		if (!unmapped.isEmpty()) {
			List<String> unmappedNames = unmapped.stream().map(Permission::getName).toList();
			log.error("CRITICAL: Found {} unmapped permissions in database: {}", unmapped.size(), unmappedNames);
			throw new IllegalStateException("Database startup failed: unmapped permissions found: " + unmappedNames);
		} else {
			log.info("Metadata verification passed: 0 unmapped permissions.");
		}
	}

	private void seedRoles() {
		Set<Permission> allPermissions = new HashSet<>(permissionRepository.findAll());

		// 1. SUPER_ADMIN Role (Full System Access)
		syncRoleDefaultPermissions(RoleType.SUPER_ADMIN.name(), "Super Administrator Role", allPermissions);

		// 2. ADMIN Role (Administrative System-wide Access)
		Set<Permission> adminPermissions = filterPermissions(allPermissions,
				"USER_", "AUTH_", "LEAD_", "LEADSOURCE_", "LEAD_STATUS_",
				"BOARD_", "GRADE_", "DASHBOARD_", "COURSE_", "PROGRAM_", "FOLLOWUP_",
				"FOLLOW_UP_", "FEEDBACK_", "DEPARTMENT_", "ROLE_", "PERMISSION_", "DROPDOWN_", "DATA_SEGREGATION_", "USER_ACTIVITY_", "EMAIL_", "INFO_PANEL_", "REPORT_", "STUDENT_WHATSAPP_", "WHATSAPP_", "DATA_CENTER_", "DC_FIELD_");
		syncRoleDefaultPermissions(RoleType.ADMIN.name(), "Administrator Role", adminPermissions);

		// 3. HOD Role (Department-level Operational & Management Access)
		Set<Permission> hodPermissions = allPermissions.stream()
				.filter(p -> {
					String n = p.getName();
					return n.equals(PermissionType.LEAD_READ.name())
							|| n.equals(PermissionType.LEAD_CREATE.name())
							|| n.equals(PermissionType.LEAD_UPDATE.name())
							|| n.equals(PermissionType.LEAD_ASSIGN.name())
							|| n.equals(PermissionType.LEAD_STATUS_CHANGE.name())
							|| n.equals(PermissionType.LEAD_AVAIL.name())
							|| n.equals(PermissionType.LEAD_FEEDBACK_CREATE.name())
							|| n.equals(PermissionType.LEAD_FOLLOWUP_CREATE.name())
							|| n.equals(PermissionType.LEAD_HISTORY_READ.name())
							|| n.equals(PermissionType.LEAD_DISTRIBUTE.name())
							|| n.equals(PermissionType.LEAD_DISTRIBUTION_PREVIEW.name())
							|| n.equals(PermissionType.LEAD_REASSIGN.name())
							|| n.equals(PermissionType.LEAD_BULK_REASSIGN.name())
							|| n.equals(PermissionType.LEAD_INTERESTED_COURSE_UPDATE.name())
							|| n.equals(PermissionType.LEAD_REGISTERED_COURSE_UPDATE.name())
							|| n.startsWith("LEAD_FIELD_")
							|| n.startsWith("FOLLOWUP_")
							|| n.startsWith("FOLLOW_UP_")
							|| n.startsWith("FEEDBACK_")
							|| n.equals(PermissionType.DASHBOARD_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_VIEW_DEPARTMENT.name())
							|| n.equals(PermissionType.DASHBOARD_COURSE_TYPE_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_PREFERENCE_UPDATE.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_ORDER_UPDATE.name())
							|| n.equals(PermissionType.DASHBOARD_USER_PREFERENCE_MANAGE.name())
							|| n.equals(PermissionType.DASHBOARD_LOW_DATA_USERS_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_LOW_DATA_USERS_READ.name())
							|| n.equals(PermissionType.DASHBOARD_USERS_NOT_LOGGED_IN_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_USERS_NOT_LOGGED_IN_READ.name())
							|| n.equals(PermissionType.DASHBOARD_FOLLOWUP_USERS_NOT_LOGGED_IN_11AM_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_FOLLOWUP_USERS_NOT_LOGGED_IN_11AM_READ.name())
							|| n.startsWith("DATA_SEGREGATION_")
							|| n.startsWith("USER_ACTIVITY_")
							|| n.equals(PermissionType.DEPARTMENT_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_USER_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_HOD_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_COUNSELLOR_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_DATA_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_DATA_CREATE.name())
							|| n.equals(PermissionType.DEPARTMENT_DATA_UPDATE.name())
							|| (n.startsWith("COURSE_") && !n.startsWith("COURSE_WHATSAPP_MESSAGE_") && !n.startsWith("COURSE_POSTER_"))
							|| n.equals(PermissionType.COURSE_WHATSAPP_MESSAGE_VIEW.name())
							|| n.equals(PermissionType.COURSE_POSTER_VIEW.name())
							|| n.startsWith("STUDENT_WHATSAPP_MESSAGE_")
							|| n.startsWith("PROGRAM_")
							|| (n.startsWith("LEAD_STATUS_") && !n.equals(PermissionType.LEAD_STATUS_HISTORY_CLEAR.name()))
							|| n.startsWith("LEADSOURCE_")
							|| n.startsWith("BOARD_")
							|| n.startsWith("STREAM_")
							|| n.startsWith("GRADE_")
							|| (n.startsWith("DROPDOWN_") && !n.equals(PermissionType.DROPDOWN_ROLE_VIEW.name()) && !n.equals(PermissionType.DROPDOWN_PERMISSION_VIEW.name()))
							|| n.equals(PermissionType.USER_READ.name())
							|| n.equals(PermissionType.AUTH_READ.name())
							|| n.equals(PermissionType.USER_COURSE_MATRIX_VIEW.name())
							|| n.equals(PermissionType.USER_PROGRAM_MATRIX_VIEW.name())
							|| (n.startsWith("REPORT_") && !n.equals(PermissionType.REPORT_ALL_DEPARTMENTS_VIEW.name()))
							|| n.startsWith("INFO_PANEL_");
				})
				.collect(Collectors.toSet());
		syncRoleDefaultPermissions(RoleType.HOD.name(), "Head of Department Role", hodPermissions);

		// 4. COUNSELOR Role (Operational / Self-level Access)
		Set<Permission> counselorPermissions = allPermissions.stream()
				.filter(p -> {
					String n = p.getName();
					return n.equals(PermissionType.LEAD_READ.name())
							|| n.equals(PermissionType.LEAD_STATUS_CHANGE.name())
							|| n.equals(PermissionType.LEAD_AVAIL.name())
							|| n.equals(PermissionType.LEAD_FEEDBACK_CREATE.name())
							|| n.equals(PermissionType.LEAD_FOLLOWUP_CREATE.name())
							|| n.equals(PermissionType.LEAD_HISTORY_READ.name())
							|| n.equals(PermissionType.LEAD_INTERESTED_COURSE_UPDATE.name())
							|| n.equals(PermissionType.LEAD_REGISTERED_COURSE_UPDATE.name())
							|| n.equals(PermissionType.LEAD_MANDATORY_ACTION_VIEW.name())
							|| n.startsWith("LEAD_FIELD_")
							|| n.equals(PermissionType.FOLLOWUP_VIEW.name())
							|| n.equals(PermissionType.FOLLOWUP_CREATE.name())
							|| n.equals(PermissionType.FOLLOWUP_UPDATE.name())
							|| n.equals(PermissionType.FOLLOW_UP_OPEN.name())
							|| n.equals(PermissionType.FOLLOW_UP_AUTO_COMPLETE.name())
							|| n.equals(PermissionType.FEEDBACK_VIEW.name())
							|| n.equals(PermissionType.FEEDBACK_CREATE.name())
							|| n.equals(PermissionType.FEEDBACK_UPDATE.name())
							|| n.equals(PermissionType.DASHBOARD_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_COURSE_TYPE_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_VIEW.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_PREFERENCE_UPDATE.name())
							|| n.equals(PermissionType.DASHBOARD_CARD_ORDER_UPDATE.name())
							|| n.equals(PermissionType.COURSE_VIEW.name())
							|| n.equals(PermissionType.PROGRAM_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_PROGRAM_VIEW.name())
							|| n.equals(PermissionType.COURSE_TYPE_VIEW.name())
							|| n.equals(PermissionType.COURSE_TEMPLATE_VIEW.name())
							|| n.equals(PermissionType.COURSE_TEMPLATE_SEND.name())
							|| n.equals(PermissionType.COURSE_TEMPLATE_SEND_EMAIL.name())
							|| n.equals(PermissionType.COURSE_TEMPLATE_SEND_WHATSAPP.name())
							|| n.equals(PermissionType.COURSE_TEMPLATE_IMAGE_SELECT.name())
							|| n.equals(PermissionType.COURSE_IMAGE_VIEW.name())
							|| n.equals(PermissionType.COURSE_POSTER_VIEW.name())
							|| n.equals(PermissionType.COURSE_USP_VIEW.name())
							|| n.equals(PermissionType.COURSE_WHATSAPP_MESSAGE_VIEW.name())
							|| n.equals(PermissionType.STUDENT_WHATSAPP_MESSAGE_PREPARE.name())
							|| n.equals(PermissionType.STUDENT_WHATSAPP_MESSAGE_SEND_ACTION.name())
							|| n.equals(PermissionType.STUDENT_WHATSAPP_MESSAGE_HISTORY_VIEW.name())
							|| n.equals(PermissionType.DEPARTMENT_VIEW.name())
							|| n.equals(PermissionType.USER_READ.name())
							|| n.equals(PermissionType.USER_ACTIVITY_VIEW.name())
							|| n.equals(PermissionType.AUTH_READ.name())
							|| n.equals(PermissionType.LEAD_STATUS_VIEW.name())
							|| n.equals(PermissionType.LEAD_STATUS_HISTORY_VIEW.name())
							|| n.equals(PermissionType.LEADSOURCE_READ.name())
							|| n.equals(PermissionType.BOARD_VIEW.name())
							|| n.equals(PermissionType.STREAM_VIEW.name())
							|| n.equals(PermissionType.GRADE_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_USER_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_DEPARTMENT_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_LEAD_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_COURSE_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_STATUS_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_SOURCE_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_GRADE_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_STREAM_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_BOARD_VIEW.name())
							|| n.equals(PermissionType.DROPDOWN_COURSE_TYPE_VIEW.name())
							|| n.equals(PermissionType.USER_COURSE_MATRIX_VIEW.name())
							|| n.equals(PermissionType.USER_PROGRAM_MATRIX_VIEW.name())
							|| n.equals(PermissionType.DATA_SEGREGATION_COURSE_USER_STATUS_ANALYTICS_VIEW.name())
							|| n.equals(PermissionType.INFO_PANEL_VIEW.name())
							|| (n.startsWith("INFO_PANEL_FIELD_") && n.endsWith("_READ"))
							|| n.equals(PermissionType.REPORT_VIEW.name())
							|| n.equals(PermissionType.REPORT_SELF_VIEW.name())
							|| n.equals(PermissionType.REPORT_EXPORT.name());
				})
				.collect(Collectors.toSet());
		syncRoleDefaultPermissions(RoleType.COUNSELOR.name(), "Counselor Operational Role", counselorPermissions);

		// 5. DATA_COLLECTION Role (Data Center Stage 1)
		Set<Permission> dataCollectionPermissions = allPermissions.stream()
				.filter(p -> Set.of(
						PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
						PermissionType.DATA_CENTER_VIEW_COLLECTED.name(),
						PermissionType.DATA_CENTER_CREATE_COLLECTED.name(),
						PermissionType.DATA_CENTER_UPDATE_COLLECTED.name(),
						PermissionType.DATA_CENTER_BULK_UPLOAD.name(),
						PermissionType.DATA_CENTER_VIEW_COLLECTION_STATS.name(),
						PermissionType.DC_FIELD_FULL_NAME_READ.name(),
						PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
						PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
						PermissionType.DC_FIELD_STUDENT_PHONE_WRITE.name(),
						PermissionType.DC_FIELD_CITY_READ.name(),
						PermissionType.DC_FIELD_CITY_WRITE.name(),
						PermissionType.DC_FIELD_STATE_READ.name(),
						PermissionType.DC_FIELD_STATE_WRITE.name(),
						PermissionType.DC_FIELD_GRADE_READ.name(),
						PermissionType.DC_FIELD_GRADE_WRITE.name(),
						PermissionType.DC_FIELD_BOARD_READ.name(),
						PermissionType.DC_FIELD_BOARD_WRITE.name(),
						PermissionType.DC_FIELD_STREAM_READ.name(),
						PermissionType.DC_FIELD_STREAM_WRITE.name(),
						PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
						PermissionType.DC_FIELD_COLLECTION_SOURCE_WRITE.name(),
						PermissionType.DROPDOWN_SOURCE_VIEW.name(),
						PermissionType.DROPDOWN_GRADE_VIEW.name(),
						PermissionType.DROPDOWN_BOARD_VIEW.name(),
						PermissionType.DROPDOWN_STREAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_VIEW.name(),
						PermissionType.DROPDOWN_PROGRAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_TYPE_VIEW.name()
				).contains(p.getName()))
				.collect(Collectors.toSet());
		syncRoleDefaultPermissions("DATA_COLLECTION", "Data Center Stage 1 - Collection Team", dataCollectionPermissions);

		// 6. DATA_VALIDATION Role (Data Center Stage 2)
		Set<Permission> dataValidationPermissions = allPermissions.stream()
				.filter(p -> Set.of(
						PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
						PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name(),
						PermissionType.DATA_CENTER_UPDATE_VALIDATION_DATA.name(),
						PermissionType.DATA_CENTER_MARK_VALIDATED.name(),
						PermissionType.DATA_CENTER_MARK_WRONG_NUMBER.name(),
						PermissionType.DATA_CENTER_MARK_BAD.name(),
						PermissionType.DATA_CENTER_VIEW_VALIDATION_STATS.name(),
						PermissionType.DC_FIELD_FULL_NAME_READ.name(),
						PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
						PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
						PermissionType.DC_FIELD_STUDENT_PHONE_WRITE.name(),
						PermissionType.DC_FIELD_PARENT_PHONE_READ.name(),
						PermissionType.DC_FIELD_PARENT_PHONE_WRITE.name(),
						PermissionType.DC_FIELD_ALTERNATE_PHONE_READ.name(),
						PermissionType.DC_FIELD_ALTERNATE_PHONE_WRITE.name(),
						PermissionType.DC_FIELD_EMAIL_READ.name(),
						PermissionType.DC_FIELD_EMAIL_WRITE.name(),
						PermissionType.DC_FIELD_CITY_READ.name(),
						PermissionType.DC_FIELD_CITY_WRITE.name(),
						PermissionType.DC_FIELD_STATE_READ.name(),
						PermissionType.DC_FIELD_STATE_WRITE.name(),
						PermissionType.DC_FIELD_COUNTRY_READ.name(),
						PermissionType.DC_FIELD_COUNTRY_WRITE.name(),
						PermissionType.DC_FIELD_GRADE_READ.name(),
						PermissionType.DC_FIELD_GRADE_WRITE.name(),
						PermissionType.DC_FIELD_BOARD_READ.name(),
						PermissionType.DC_FIELD_BOARD_WRITE.name(),
						PermissionType.DC_FIELD_STREAM_READ.name(),
						PermissionType.DC_FIELD_STREAM_WRITE.name(),
						PermissionType.DC_FIELD_SCHOOL_READ.name(),
						PermissionType.DC_FIELD_SCHOOL_WRITE.name(),
						PermissionType.DC_FIELD_COURSE_TYPE_READ.name(),
						PermissionType.DC_FIELD_COURSE_TYPE_WRITE.name(),
						PermissionType.DC_FIELD_COURSE_READ.name(),
						PermissionType.DC_FIELD_COURSE_WRITE.name(),
						PermissionType.DC_FIELD_PROGRAM_READ.name(),
						PermissionType.DC_FIELD_PROGRAM_WRITE.name(),
						PermissionType.DC_FIELD_SPECIALIZATION_READ.name(),
						PermissionType.DC_FIELD_SPECIALIZATION_WRITE.name(),
						PermissionType.DC_FIELD_ACADEMIC_DETAILS_READ.name(),
						PermissionType.DC_FIELD_ACADEMIC_DETAILS_WRITE.name(),
						PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
						PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name(),
						PermissionType.DC_FIELD_VALIDATION_REMARKS_WRITE.name(),
						PermissionType.DC_FIELD_FOLLOW_UP_READ.name(),
						PermissionType.DC_FIELD_FOLLOW_UP_WRITE.name(),
						PermissionType.DROPDOWN_GRADE_VIEW.name(),
						PermissionType.DROPDOWN_BOARD_VIEW.name(),
						PermissionType.DROPDOWN_STREAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_VIEW.name(),
						PermissionType.DROPDOWN_PROGRAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_TYPE_VIEW.name()
				).contains(p.getName()))
				.collect(Collectors.toSet());
		syncRoleDefaultPermissions("DATA_VALIDATION", "Data Center Stage 2 - Validation Team", dataValidationPermissions);

		// 7. DATA_COMMUNITY Role (Data Center Stage 3)
		Set<Permission> dataCommunityPermissions = allPermissions.stream()
				.filter(p -> Set.of(
						PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
						PermissionType.DATA_CENTER_VIEW_COMMUNITY.name(),
						PermissionType.DATA_CENTER_UPDATE_COMMUNITY_DATA.name(),
						PermissionType.DATA_CENTER_MARK_COMMUNITY.name(),
						PermissionType.DATA_CENTER_VIEW_COMMUNITY_STATS.name(),
						PermissionType.DC_FIELD_FULL_NAME_READ.name(),
						PermissionType.DC_FIELD_FULL_NAME_WRITE.name(),
						PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
						PermissionType.DC_FIELD_PARENT_PHONE_READ.name(),
						PermissionType.DC_FIELD_ALTERNATE_PHONE_READ.name(),
						PermissionType.DC_FIELD_ALTERNATE_PHONE_WRITE.name(),
						PermissionType.DC_FIELD_EMAIL_READ.name(),
						PermissionType.DC_FIELD_EMAIL_WRITE.name(),
						PermissionType.DC_FIELD_CITY_READ.name(),
						PermissionType.DC_FIELD_CITY_WRITE.name(),
						PermissionType.DC_FIELD_STATE_READ.name(),
						PermissionType.DC_FIELD_STATE_WRITE.name(),
						PermissionType.DC_FIELD_COUNTRY_READ.name(),
						PermissionType.DC_FIELD_COUNTRY_WRITE.name(),
						PermissionType.DC_FIELD_ADDRESS_READ.name(),
						PermissionType.DC_FIELD_ADDRESS_WRITE.name(),
						PermissionType.DC_FIELD_PREFERRED_LOCATION_READ.name(),
						PermissionType.DC_FIELD_PREFERRED_LOCATION_WRITE.name(),
						PermissionType.DC_FIELD_PERSONAL_DETAILS_READ.name(),
						PermissionType.DC_FIELD_PERSONAL_DETAILS_WRITE.name(),
						PermissionType.DC_FIELD_GRADE_READ.name(),
						PermissionType.DC_FIELD_GRADE_WRITE.name(),
						PermissionType.DC_FIELD_BOARD_READ.name(),
						PermissionType.DC_FIELD_BOARD_WRITE.name(),
						PermissionType.DC_FIELD_STREAM_READ.name(),
						PermissionType.DC_FIELD_STREAM_WRITE.name(),
						PermissionType.DC_FIELD_SCHOOL_READ.name(),
						PermissionType.DC_FIELD_SCHOOL_WRITE.name(),
						PermissionType.DC_FIELD_COURSE_TYPE_READ.name(),
						PermissionType.DC_FIELD_COURSE_TYPE_WRITE.name(),
						PermissionType.DC_FIELD_COURSE_READ.name(),
						PermissionType.DC_FIELD_COURSE_WRITE.name(),
						PermissionType.DC_FIELD_INTERESTED_COURSES_READ.name(),
						PermissionType.DC_FIELD_INTERESTED_COURSES_WRITE.name(),
						PermissionType.DC_FIELD_PROGRAM_READ.name(),
						PermissionType.DC_FIELD_PROGRAM_WRITE.name(),
						PermissionType.DC_FIELD_SPECIALIZATION_READ.name(),
						PermissionType.DC_FIELD_SPECIALIZATION_WRITE.name(),
						PermissionType.DC_FIELD_ACADEMIC_DETAILS_READ.name(),
						PermissionType.DC_FIELD_ACADEMIC_DETAILS_WRITE.name(),
						PermissionType.DC_FIELD_COLLECTION_SOURCE_READ.name(),
						PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name(),
						PermissionType.DC_FIELD_COMMUNITY_REMARKS_READ.name(),
						PermissionType.DC_FIELD_COMMUNITY_REMARKS_WRITE.name(),
						PermissionType.DC_FIELD_FOLLOW_UP_READ.name(),
						PermissionType.DC_FIELD_FOLLOW_UP_WRITE.name(),
						PermissionType.DROPDOWN_GRADE_VIEW.name(),
						PermissionType.DROPDOWN_BOARD_VIEW.name(),
						PermissionType.DROPDOWN_STREAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_VIEW.name(),
						PermissionType.DROPDOWN_PROGRAM_VIEW.name(),
						PermissionType.DROPDOWN_COURSE_TYPE_VIEW.name(),
						PermissionType.DROPDOWN_SOURCE_VIEW.name()
				).contains(p.getName()))
				.collect(Collectors.toSet());
		syncRoleDefaultPermissions("DATA_COMMUNITY", "Data Center Stage 3 - Community Team", dataCommunityPermissions);
	}

	private Set<Permission> filterPermissions(Set<Permission> allPermissions, String... prefixes) {
		return allPermissions.stream()
				.filter(p -> {
					for (String prefix : prefixes) {
						if (p.getName().startsWith(prefix) || p.getName().equals(prefix)) {
							return true;
						}
					}
					return false;
				})
				.collect(Collectors.toSet());
	}

	private void syncRoleDefaultPermissions(String name, String description, Set<Permission> defaultPermissions) {
		Optional<Role> roleOpt = roleRepository.findByName(name);
		if (roleOpt.isEmpty()) {
			Role role = Role.builder()
					.name(name)
					.description(description)
					.active(true)
					.permissions(new HashSet<>(defaultPermissions))
					.build();
			roleRepository.save(role);
			log.info("Created default role: {} with {} initial permissions", name, defaultPermissions.size());
		} else {
			Role role = roleOpt.get();
			if (role.getPermissions() == null) {
				role.setPermissions(new HashSet<>());
			}
			boolean modified = false;
			for (Permission p : defaultPermissions) {
				if (!role.getPermissions().contains(p)) {
					role.getPermissions().add(p);
					modified = true;
				}
			}
			if (modified) {
				roleRepository.save(role);
				log.info("Added newly introduced default permissions to role {}. Total permissions now: {}", name, role.getPermissions().size());
			} else {
				log.debug("Role {} is up-to-date with default permissions. Dynamic RBAC preserved.", name);
			}
		}
	}

	private void seedDepartments() {
		createDepartmentIfNotExist("Admissions", "ADM", "Student Admissions & Enrollment Department");
		createDepartmentIfNotExist("Marketing", "MKT", "Lead Generation & Marketing Department");
//		createDepartmentIfNotExist("Academics", "ACA", "Academic Course Guidance Department");
//		createDepartmentIfNotExist("Finance", "FIN", "Fee Processing & Financial Aid Department");
	}

	private void createDepartmentIfNotExist(String name, String code, String description) {
		if (!departmentRepository.findByCodeIgnoreCaseAndIsDeletedFalse(code).isPresent()) {
			Department dept = Department.builder()
					.name(name)
					.code(code)
					.description(description)
					.active(true)
					.build();
			departmentRepository.save(dept);
			log.info("Seeded default department: {} ({})", name, code);
		}
	}

	private void migrateLegacyUserRoleToCounselor() {
		Optional<Role> legacyUserRoleOpt = roleRepository.findByName(RoleType.USER.name());
		if (legacyUserRoleOpt.isEmpty()) {
			return;
		}
		Role legacyUserRole = legacyUserRoleOpt.get();
		Role counselorRole = roleRepository.findByName(RoleType.COUNSELOR.name())
				.orElseThrow(() -> new RuntimeException("COUNSELOR role not seeded before migration"));

		Department defaultDept = departmentRepository.findByCodeIgnoreCaseAndIsDeletedFalse("ADM").orElse(null);

		List<User> allUsers = userRepository.findAll();
		int migratedCount = 0;
		for (User user : allUsers) {
			if (user.getRoles() != null && user.getRoles().contains(legacyUserRole)) {
				user.getRoles().remove(legacyUserRole);
				user.getRoles().add(counselorRole);

				if ((user.getDepartments() == null || user.getDepartments().isEmpty()) && defaultDept != null) {
					if (user.getDepartments() == null) {
						user.setDepartments(new HashSet<>());
					}
					user.getDepartments().add(defaultDept);
				}
				userRepository.save(user);
				migratedCount++;
			}
		}

		if (migratedCount > 0) {
			log.info("Migrated {} users from legacy USER role to COUNSELOR role while preserving user data and department mappings", migratedCount);
		}

		if (legacyUserRole.isActive()) {
			legacyUserRole.setActive(false);
			roleRepository.save(legacyUserRole);
			log.info("Marked legacy USER role as inactive");
		}
	}

	private void seedUsers() {
		Department defaultDept = departmentRepository.findByCodeIgnoreCaseAndIsDeletedFalse("ADM").orElse(null);

		// 1. Seed default Super Admin
		if (!userRepository.findByUsername("superadmin").isPresent() && !userRepository.existsByEmail("superadmin@datadistribution.com")) {
			Role superAdminRole = roleRepository.findByName(RoleType.SUPER_ADMIN.name())
					.orElseThrow(() -> new RuntimeException("SUPER_ADMIN role not seeded"));

			User superAdmin = User.builder()
					.firstName("Super")
					.lastName("Admin")
					.email("superadmin@datadistribution.com")
					.phone("+919999999999")
					.username("superadmin")
					.password(passwordEncoder.encode(defaultSuperAdminPassword))
					.active(true)
					.locked(false)
					.emailVerified(true)
					.roles(new HashSet<>(Set.of(superAdminRole)))
					.tokenVersion(1L)
					.build();
			userRepository.save(superAdmin);
			log.info("Seeded default superadmin user (without department mapping)");
		}

		// 2. Seed default Admin
		if (!userRepository.findByUsername("admin").isPresent() && !userRepository.existsByEmail("admin@datadistribution.com")) {
			Role adminRole = roleRepository.findByName(RoleType.ADMIN.name())
					.orElseThrow(() -> new RuntimeException("ADMIN role not seeded"));

			User admin = User.builder()
					.firstName("Standard")
					.lastName("Admin")
					.email("admin@datadistribution.com")
					.phone("+918888888888")
					.username("admin")
					.password(passwordEncoder.encode(defaultAdminPassword))
					.active(true)
					.locked(false)
					.emailVerified(true)
					.roles(new HashSet<>(Set.of(adminRole)))
					.tokenVersion(1L)
					.build();
			userRepository.save(admin);
			log.info("Seeded default admin user (without department mapping)");
		}

		// 3. Seed default HOD
		if (!userRepository.findByUsername("hod").isPresent() && !userRepository.existsByEmail("hod@datadistribution.com")) {
			Role hodRole = roleRepository.findByName(RoleType.HOD.name())
					.orElseThrow(() -> new RuntimeException("HOD role not seeded"));

			Set<Department> hodDepts = new HashSet<>();
			if (defaultDept != null) {
				hodDepts.add(defaultDept);
			}

			User hod = User.builder()
					.firstName("Head")
					.lastName("Department")
					.email("hod@datadistribution.com")
					.phone("+917777777777")
					.username("hod")
					.password(passwordEncoder.encode(defaultHodPassword))
					.active(true)
					.locked(false)
					.emailVerified(true)
					.hodAccessType(com.app.datadistribution.enums.HodAccessType.FULL_ACCESS)
					.roles(new HashSet<>(Set.of(hodRole)))
					.departments(hodDepts)
					.tokenVersion(1L)
					.build();
			userRepository.save(hod);
			log.info("Seeded default HOD user (mapped to department: Admissions, FULL_ACCESS)");
		}

		// 4. Seed default Counselor
		if (!userRepository.findByUsername("counselor").isPresent() && !userRepository.existsByEmail("counselor@datadistribution.com")) {
			Role counselorRole = roleRepository.findByName(RoleType.COUNSELOR.name())
					.orElseThrow(() -> new RuntimeException("COUNSELOR role not seeded"));

			Set<Department> counselorDepts = new HashSet<>();
			if (defaultDept != null) {
				counselorDepts.add(defaultDept);
			}

			User counselor = User.builder()
					.firstName("Lead")
					.lastName("Counselor")
					.email("counselor@datadistribution.com")
					.phone("+916666666666")
					.username("counselor")
					.password(passwordEncoder.encode(defaultCounselorPassword))
					.active(true)
					.locked(false)
					.emailVerified(true)
					.roles(new HashSet<>(Set.of(counselorRole)))
					.departments(counselorDepts)
					.tokenVersion(1L)
					.build();
			userRepository.save(counselor);
			log.info("Seeded default counselor user (mapped to department: Admissions)");
		}
	}

	private void seedLeadStatuses() {

	    // =========================
	    // ROOT STATUS
	    // =========================
	    createStatusIfNotExist("Raw", "RAW", "New lead received. Define the lead type as Inbound or Outbound.", 1, SentimentCategory.NEUTRAL, null, false, null, false);

	    // =========================
	    // PRIMARY OUTCOMES
	    // =========================
	    createStatusIfNotExist("Connected", "CONNECTED", "Contact successfully established with the lead.", 2, SentimentCategory.POSITIVE, "RAW", false, null, false);
	    createStatusIfNotExist("Not Connected", "NOT_CONNECTED", "Unable to establish contact with the lead.", 3, SentimentCategory.NEGATIVE, "RAW", true, 2, false);

	    // =========================
	    // CONNECTED FLOW
	    // =========================
	    createStatusIfNotExist("Interested", "INTERESTED", "Lead has shown interest in the course or service.", 4, SentimentCategory.POSITIVE, "CONNECTED", false, null, false);
	    createStatusIfNotExist("Bad", "BAD", "Invalid, incorrect, duplicate, or unusable lead.", 5, SentimentCategory.NEGATIVE, "CONNECTED", false, null, false);
	    createStatusIfNotExist("Not Interested", "NOT_INTERESTED", "Lead is currently not interested.", 6, SentimentCategory.NEGATIVE, "CONNECTED", false, null, false);

	    // =========================
	    // INTERESTED -> FOLLOW-UP FLOW
	    // =========================
	    createStatusIfNotExist("Form Follow-Up", "FORM_FOLLOW_UP", "Lead is interested and requires follow-up regarding form submission.", 7, SentimentCategory.NEUTRAL, "INTERESTED", false, null, true);
	    createStatusIfNotExist("Counseling Follow-Up", "COUNSELING_FOLLOW_UP", "Lead requires counseling and further follow-up.", 8, SentimentCategory.NEUTRAL, "INTERESTED", false, null, true);

	    // =========================
	    // FORM FOLLOW-UP OUTCOMES
	    // =========================
	    createStatusIfNotExist("Registered", "REGISTERED", "Lead has successfully completed registration.", 9, SentimentCategory.POSITIVE, "FORM_FOLLOW_UP", false, null, false);
	    createStatusIfNotExist("Form Not Interested", "FORM_NOT_INTERESTED", "Lead is not interested in completing the registration form.", 10, SentimentCategory.NEGATIVE, "FORM_FOLLOW_UP", false, null, false);
	    createStatusIfNotExist("Continuous Form Follow-Up", "CONTINUOUS_FORM_FOLLOW_UP", "Lead requires continuous follow-up for form completion.", 11, SentimentCategory.NEUTRAL, "FORM_FOLLOW_UP", false, null, true);

	    // =========================
	    // COUNSELING FOLLOW-UP FLOW
	    // =========================
	    createStatusIfNotExist("Continuous Follow-Up", "CONTINUOUS_FOLLOW_UP", "Lead requires continuous counseling follow-up.", 12, SentimentCategory.NEUTRAL, "COUNSELING_FOLLOW_UP", false, null, true);
	    createStatusIfNotExist("Interested Follow-Up", "INTERESTED_FOLLOW_UP", "Interested lead requires additional follow-up.", 13, SentimentCategory.POSITIVE, "CONTINUOUS_FOLLOW_UP", false, null, true);
	    createStatusIfNotExist("Go To Form Follow-Up", "GO_TO_FORM_FOLLOW_UP", "Move the interested lead to the form follow-up process.", 14, SentimentCategory.POSITIVE, "INTERESTED_FOLLOW_UP", false, null, true);
	    createStatusIfNotExist("Counseling Not Interested", "COUNSELING_NOT_INTERESTED", "Lead became not interested after counseling follow-up.", 15, SentimentCategory.NEGATIVE, "CONTINUOUS_FOLLOW_UP", false, null, false);

	    // =========================
	    // NOT CONNECTED FOLLOW-UP FLOW (SEQUENTIAL & DAILY LIMIT)
	    // =========================
	    createStatusIfNotExist("Not Connected - 1", "NOT_CONNECTED_1", "First unsuccessful contact attempt.", 16, SentimentCategory.NEGATIVE, "NOT_CONNECTED", true, 2, false);
	    createStatusIfNotExist("Not Connected - 2", "NOT_CONNECTED_2", "Second unsuccessful contact attempt.", 17, SentimentCategory.NEGATIVE, "NOT_CONNECTED_1", true, 2, false);
	    createStatusIfNotExist("Not Connected - 3", "NOT_CONNECTED_3", "Third unsuccessful contact attempt.", 18, SentimentCategory.NEGATIVE, "NOT_CONNECTED_2", true, 2, false);
	    createStatusIfNotExist("Finally Not Connected", "FINALLY_NOT_CONNECTED", "All contact attempts have failed and the lead is marked as finally not connected.", 19, SentimentCategory.NEGATIVE, "NOT_CONNECTED_3", true, 2, false);

	    migrateExistingLeadStatusData();
	}

	private void createStatusIfNotExist(String name, String code, String description, int displayOrder, SentimentCategory sentimentCategory, String parentCode, boolean isSequential, Integer dailyAttemptLimit, boolean isFollowUpStatus) {
		LeadStatus parent = parentCode != null ? leadStatusRepository.findByCodeIgnoreCase(parentCode).orElse(null) : null;
		Optional<LeadStatus> existingOpt = leadStatusRepository.findByCodeIgnoreCase(code);
		if (existingOpt.isEmpty()) {
			LeadStatus status = LeadStatus.builder()
					.name(name)
					.code(code)
					.description(description)
					.displayOrder(displayOrder)
					.sentimentCategory(sentimentCategory)
					.parentStatus(parent)
					.isSequential(isSequential)
					.dailyAttemptLimit(dailyAttemptLimit)
					.isFollowUpStatus(isFollowUpStatus)
					.active(true)
					.build();
			leadStatusRepository.save(status);
			log.info("Seeded default lead status: {} ({}) with parent: {}, followUpStatus: {}", name, code, parentCode, isFollowUpStatus);
		} else {
			LeadStatus status = existingOpt.get();
			boolean modified = false;
			if (status.getParentStatus() == null && parent != null) {
				status.setParentStatus(parent);
				modified = true;
			}
			if (status.isSequential() != isSequential) {
				status.setSequential(isSequential);
				modified = true;
			}
			if (dailyAttemptLimit != null && (status.getDailyAttemptLimit() == null || !status.getDailyAttemptLimit().equals(dailyAttemptLimit))) {
				status.setDailyAttemptLimit(dailyAttemptLimit);
				modified = true;
			}
			if (status.isFollowUpStatus() != isFollowUpStatus) {
				status.setFollowUpStatus(isFollowUpStatus);
				modified = true;
			}
			if (modified) {
				leadStatusRepository.save(status);
				log.info("Updated hierarchy/follow-up metadata on lead status: {}", code);
			}
		}
	}

	private void migrateExistingLeadStatusData() {
		if (columnExists("leads", "current_status")) {
			try {
				entityManager.createNativeQuery(
					"UPDATE leads l " +
					"JOIN lead_statuses ls ON LOWER(l.current_status) = LOWER(ls.code) " +
					"SET l.lead_status_id = ls.id " +
					"WHERE l.lead_status_id IS NULL AND l.current_status IS NOT NULL"
				).executeUpdate();
			} catch (Exception e) {
				log.debug("Native migration for leads.lead_status_id skipped or completed: {}", e.getMessage());
			}
		}
	}

	private boolean columnExists(String tableName, String columnName) {
		try {
			Object result = entityManager.createNativeQuery(
				"SELECT COUNT(*) FROM information_schema.columns " +
				"WHERE table_schema = DATABASE() AND table_name = :tableName AND column_name = :columnName"
			)
			.setParameter("tableName", tableName)
			.setParameter("columnName", columnName)
			.getSingleResult();
			return result != null && ((Number) result).longValue() > 0;
		} catch (Exception e) {
			log.debug("Column exists check failed for {}.{}: {}", tableName, columnName, e.getMessage());
			return false;
		}
	}

	private void seedLeadSources() {
		createSourceIfNotExist("Organic Website", "ORGANIC_WEBSITE", "Direct inbound traffic via company website");
		createSourceIfNotExist("Google Ads", "GOOGLE_ADS", "Paid search marketing campaigns on Google");
		createSourceIfNotExist("Meta Ads", "META_ADS", "Facebook and Instagram marketing campaigns");
		createSourceIfNotExist("LinkedIn", "LINKEDIN", "Professional networking outreach and sponsored content");
		createSourceIfNotExist("Referral", "REFERRAL", "Word of mouth or existing client referral");
		createSourceIfNotExist("Cold Call", "COLD_CALL", "Outbound phone sales outreach");

		// Canonical University Website Inbound Lead Sources
		createSourceIfNotExist("Website - Campus Tour", "WEBSITE_CAMPUS_TOUR", "Leads from University Website Campus Tour Form");
		createSourceIfNotExist("Website - Contact Query", "WEBSITE_CONTACT_QUERY", "Leads from University Website Contact Query Form");
		createSourceIfNotExist("Website - Placement", "WEBSITE_PLACEMENT", "Leads from University Website Placement Inquiry Form");
		createSourceIfNotExist("Website - Course Enquiry", "WEBSITE_COURSE_ENQUIRY", "Leads from University Website Course Enquiry Form");
		createSourceIfNotExist("Website - Fees Inquiry", "WEBSITE_FEES_INQUIRY", "Leads from University Website Fees Inquiry Form");
		createSourceIfNotExist("Website - University Comparison", "WEBSITE_UNIVERSITY_COMPARISON", "Leads from University Website University Comparison Form");
		createSourceIfNotExist("Website - Virtual Tour", "WEBSITE_VIRTUAL_TOUR", "Leads from University Website Virtual Tour Form");
		createSourceIfNotExist("Website - Google Ads", "WEBSITE_GOOGLE_ADS", "Leads from Website Google Ads Campaign Form");
		createSourceIfNotExist("Website - Newspaper", "WEBSITE_NEWSPAPER", "Leads from Website Newspaper Campaign Form");

		migrateExistingLeadSourceData();
	}

	private void createSourceIfNotExist(String name, String code, String description) {
		if (leadSourceRepository.findByCodeIgnoreCase(code).isEmpty()
				&& leadSourceRepository.findByNameIgnoreCase(name).isEmpty()) {
			com.app.datadistribution.entity.LeadSource source = com.app.datadistribution.entity.LeadSource.builder()
					.name(name)
					.code(code)
					.description(description)
					.active(true)
					.build();
			leadSourceRepository.save(source);
			log.info("Seeded default lead source: {} ({})", name, code);
		}
	}

	private void migrateExistingLeadSourceData() {
		if (columnExists("leads", "source")) {
			try {
				entityManager.createNativeQuery(
					"INSERT IGNORE INTO lead_lead_sources (lead_id, lead_source_id) " +
					"SELECT l.id, ls.id " +
					"FROM leads l " +
					"JOIN lead_sources ls ON LOWER(l.source) = LOWER(ls.code) " +
					"WHERE l.source IS NOT NULL"
				).executeUpdate();
			} catch (Exception e) {
				log.debug("Native migration for lead_sources skipped or completed: {}", e.getMessage());
			}
		}
	}

	private void seedBoards() {
		createBoardIfNotExist("CBSE", "CBSE", "Central Board of Secondary Education");
		createBoardIfNotExist("ICSE", "ICSE", "Indian Certificate of Secondary Education");
		createBoardIfNotExist("State Board", "STATE_BOARD", "Respective State Higher Secondary Education Board");
		createBoardIfNotExist("IB", "IB", "International Baccalaureate Diploma Program");
	}

	private void createBoardIfNotExist(String name, String code, String description) {
		if (!boardRepository.findByCodeIgnoreCase(code).isPresent()) {
			Board board = Board.builder()
					.name(name)
					.code(code)
					.description(description)
					.active(true)
					.build();
			boardRepository.save(board);
			log.info("Seeded default board: {} ({})", name, code);
		}
	}

//	private void seedGrades() {
//		createGradeIfNotExist("Grade 9", "GRADE_9", "9th Grade / High School Freshman", 1);
//		createGradeIfNotExist("Grade 10", "GRADE_10", "10th Grade / Secondary School", 2);
//		createGradeIfNotExist("Grade 11", "GRADE_11", "11th Grade / Higher Secondary 1st Year", 3);
//		createGradeIfNotExist("Grade 12", "GRADE_12", "12th Grade / Higher Secondary Senior", 4);
//		createGradeIfNotExist("Undergraduate", "UG", "Bachelor Degree Aspirant / Student", 5);
//	}

//	private void createGradeIfNotExist(String name, String code, String description, int displayOrder) {
//		if (!gradeRepository.findByCodeIgnoreCase(code).isPresent()) {
//			Grade grade = Grade.builder()
//					.name(name)
//					.code(code)
//					.description(description)
//					.displayOrder(displayOrder)
//					.active(true)
//					.build();
//			gradeRepository.save(grade);
//			log.info("Seeded default grade: {} ({})", name, code);
//		}
//	}

	private void seedDashboardCards() {
		Set<com.app.datadistribution.entity.Role> allRoles = new HashSet<>(roleRepository.findAll());

		createCardIfNotExist("TOTAL_LEADS", "Total System Leads", "Summary of total recorded active leads", "OVERVIEW", "STAT_CARD", "users", 1, allRoles);
		createCardIfNotExist("NEW_LEADS_TODAY", "Today's New Inbound Leads", "Count of leads created today", "OVERVIEW", "STAT_CARD", "user-plus", 2, allRoles);
		createCardIfNotExist("HOT_LEADS_COUNT", "Hot Leads Count", "Leads with HOT_LEAD status", "OVERVIEW", "STAT_CARD", "flame", 3, allRoles);
		createCardIfNotExist("CONVERSION_RATE", "Overall Lead Conversion Rate", "Percentage of registered leads against total", "OVERVIEW", "STAT_CARD", "trending-up", 4, allRoles);

		createCardIfNotExist("LEAD_STATUS_DISTRIBUTION", "Lead Status Breakdown", "Distribution of leads by current status", "ANALYTICS", "PIE_CHART", "pie-chart", 5, allRoles);
		createCardIfNotExist("LEAD_SOURCE_DISTRIBUTION", "Lead Source Breakdown", "Distribution of leads by inbound channel", "ANALYTICS", "BAR_CHART", "bar-chart-2", 6, allRoles);
		createCardIfNotExist("COURSE_INTEREST_BREAKDOWN", "Course Interest Breakdown", "Leads grouped by interested courses", "ANALYTICS", "DONUT_CHART", "disc", 7, allRoles);
		createCardIfNotExist("BOARD_GRADE_DISTRIBUTION", "Board & Grade Breakdown", "Leads grouped by education board & grade", "ANALYTICS", "BAR_CHART", "layers", 8, allRoles);

		createCardIfNotExist("PENDING_FOLLOW_UPS", "Pending Follow-Ups", "Actionable pending follow-up schedules", "OPERATIONS", "LIST", "calendar", 9, allRoles);
		createCardIfNotExist("TODAY_FOLLOW_UPS", "Today's Scheduled Follow-Ups", "Follow-ups due for contact today", "OPERATIONS", "LIST", "clock", 10, allRoles);
		createCardIfNotExist("OVERDUE_FOLLOW_UPS", "Overdue Follow-Ups Alert", "Follow-ups past their scheduled time", "OPERATIONS", "LIST", "alert-circle", 11, allRoles);
		createCardIfNotExist("RECENT_ACTIVITY", "Recent System Activity", "Recent status changes and feedback logs", "ACTIVITY", "LIST", "history", 12, allRoles);
		createCardIfNotExist("LOW_DATA_USERS", "Low Data Users Alert", "Count of users with unavailed leads below threshold", "OPERATIONS", "STAT_CARD", "user-minus", 13, allRoles);
		createCardIfNotExist("USERS_NOT_LOGGED_IN", "Users Not Logged In Today", "Count of eligible users who have not logged in today", "OPERATIONS", "STAT_CARD", "user-x", 14, allRoles);
		createCardIfNotExist("FOLLOWUP_USERS_NOT_LOGGED_IN_11AM", "Follow-up Users Not Logged In by 11 AM", "Count of users with scheduled follow-ups today who did not log in by 11 AM IST", "OPERATIONS", "STAT_CARD", "clock-alert", 15, allRoles);
		createCardIfNotExist("TOTAL_ALLOTTED_DATA", "Total Allotted Data", "Count of leads currently assigned to users", "OVERVIEW", "STAT_CARD", "user-check", 16, allRoles);
		createCardIfNotExist("TOTAL_UNALLOTTED_DATA", "Total Unallotted Data", "Count of leads currently unassigned", "OVERVIEW", "STAT_CARD", "user-x", 17, allRoles);
		createCardIfNotExist("TOTAL_AVAILED_DATA", "Total Availed Data", "Count of leads currently marked as availed", "OVERVIEW", "STAT_CARD", "check-circle", 18, allRoles);
		createCardIfNotExist("TOTAL_FOLLOWUPS_TODAY", "Today's Follow-Ups", "Count of follow-ups scheduled for today", "OVERVIEW", "STAT_CARD", "clock", 19, allRoles);
		createCardIfNotExist("TOTAL_MULTI_SOURCE_DATA", "Total Multi Source Data", "Count of leads with multiple inbound sources", "OVERVIEW", "STAT_CARD", "share-2", 20, allRoles);
	}

	private void createCardIfNotExist(String code, String name, String description, String section, String cardType, String icon, int displayOrder, Set<com.app.datadistribution.entity.Role> roles) {
		if (!dashboardCardRepository.findByCodeIgnoreCase(code).isPresent()) {
			com.app.datadistribution.entity.DashboardCard card = com.app.datadistribution.entity.DashboardCard.builder()
					.code(code)
					.name(name)
					.description(description)
					.section(section)
					.cardType(cardType)
					.icon(icon)
					.displayOrder(displayOrder)
					.active(true)
					.allowedRoles(roles)
					.build();
			dashboardCardPermissionService.registerCardAndPermission(card);
			log.info("Seeded default dashboard card with unique permission: {} ({})", name, code);
		} else {
			dashboardCardRepository.findByCodeIgnoreCase(code).ifPresent(dashboardCardPermissionService::registerCardAndPermission);
		}
	}

	private void seedPrograms() {
		createProgramIfNotExist("School of Management", "SOM", "Faculty of Management Studies & Business Administration");
		createProgramIfNotExist("School of Engineering & Technology", "SOET", "Faculty of Engineering, Computing & Applied Sciences");
		createProgramIfNotExist("School of Law", "SOL", "Faculty of Legal Studies & Constitutional Law");
		createProgramIfNotExist("School of Commerce", "SOC", "Faculty of Commerce, Accounting & Finance");
		createProgramIfNotExist("School of Humanities & Social Sciences", "SOHSS", "Faculty of Arts, Media, Literature & Social Sciences");
		createProgramIfNotExist("School of Design", "SOD", "Faculty of Architecture, Fashion & Industrial Design");

		// Auto-map existing courses to programs if not mapped yet
		List<com.app.datadistribution.entity.Course> courses = courseRepository.findAll();
		if (!courses.isEmpty()) {
			programRepository.findAll().forEach(program -> {
				if (program.getCourses() == null || program.getCourses().isEmpty()) {
					Set<com.app.datadistribution.entity.Course> matchedCourses = new HashSet<>();
					String pCode = program.getCode();
					for (com.app.datadistribution.entity.Course course : courses) {
						String cName = course.getCourseName() != null ? course.getCourseName().toLowerCase() : "";
						String cCode = course.getCourseCode() != null ? course.getCourseCode().toLowerCase() : "";
						if ("SOM".equalsIgnoreCase(pCode) && (cName.contains("mba") || cName.contains("bba") || cName.contains("management") || cName.contains("business") || cCode.contains("mba") || cCode.contains("bba"))) {
							matchedCourses.add(course);
						} else if ("SOET".equalsIgnoreCase(pCode) && (cName.contains("tech") || cName.contains("engineering") || cName.contains("bca") || cName.contains("mca") || cName.contains("computer") || cCode.contains("cs") || cCode.contains("it") || cCode.contains("bca") || cCode.contains("mca"))) {
							matchedCourses.add(course);
						} else if ("SOL".equalsIgnoreCase(pCode) && (cName.contains("law") || cName.contains("llb") || cName.contains("ll.b") || cName.contains("llm") || cCode.contains("law") || cCode.contains("llb"))) {
							matchedCourses.add(course);
						} else if ("SOC".equalsIgnoreCase(pCode) && (cName.contains("com") || cName.contains("b.com") || cName.contains("m.com") || cName.contains("accounting") || cName.contains("finance"))) {
							matchedCourses.add(course);
						} else if ("SOD".equalsIgnoreCase(pCode) && (cName.contains("design") || cName.contains("b.des") || cName.contains("m.des") || cName.contains("fashion") || cName.contains("animation"))) {
							matchedCourses.add(course);
						}
					}
					if (matchedCourses.isEmpty()) {
						matchedCourses.addAll(courses);
					}
					program.setCourses(matchedCourses);
					programRepository.save(program);
					log.info("Mapped {} courses to program: {}", matchedCourses.size(), program.getName());
				}
			});
		}
	}

	private void createProgramIfNotExist(String name, String code, String description) {
		if (!programRepository.findByCodeIgnoreCase(code).isPresent() && !programRepository.findByNameIgnoreCase(name).isPresent()) {
			com.app.datadistribution.entity.Program program = com.app.datadistribution.entity.Program.builder()
					.name(name)
					.code(code)
					.description(description)
					.status(com.app.datadistribution.enums.Status.ACTIVE)
					.build();
			programRepository.save(program);
			log.info("Seeded default program: {} ({})", name, code);
		}
	}

	private void backfillLeadPrograms() {
		try {
			entityManager.createNativeQuery(
				"INSERT IGNORE INTO lead_programs (lead_id, program_id) " +
				"SELECT id, program_id FROM leads " +
				"WHERE program_id IS NOT NULL AND is_deleted = false"
			).executeUpdate();

			entityManager.createNativeQuery(
				"INSERT IGNORE INTO lead_programs (lead_id, program_id) " +
				"SELECT l.id, pc.program_id " +
				"FROM leads l " +
				"JOIN program_courses pc ON l.course_id = pc.course_id " +
				"LEFT JOIN lead_programs lp ON l.id = lp.lead_id " +
				"WHERE lp.lead_id IS NULL AND l.course_id IS NOT NULL AND l.is_deleted = false"
			).executeUpdate();
			log.info("Backfilled lead_programs table successfully.");
		} catch (Exception e) {
			log.warn("Non-destructive lead_programs backfill skipped or completed: {}", e.getMessage());
		}
	}

	private void backfillLeadCourseTypes() {
		try {
			entityManager.createNativeQuery(
				"UPDATE leads l JOIN courses c ON l.course_id = c.id " +
				"SET l.course_type_id = c.course_type_id " +
				"WHERE l.course_type_id IS NULL AND c.course_type_id IS NOT NULL AND l.is_deleted = false AND c.is_deleted = false"
			).executeUpdate();

			entityManager.createNativeQuery(
				"UPDATE leads l JOIN lead_interested_courses lic ON l.id = lic.lead_id JOIN courses c ON lic.course_id = c.id " +
				"SET l.course_type_id = c.course_type_id " +
				"WHERE l.course_type_id IS NULL AND c.course_type_id IS NOT NULL AND l.is_deleted = false AND c.is_deleted = false"
			).executeUpdate();
			log.info("Backfilled lead course_type_id successfully.");
		} catch (Exception e) {
			log.warn("Non-destructive lead course_type_id backfill skipped or completed: {}", e.getMessage());
		}
	}

	private void cleanupActiveFollowUpsForRegisteredLeads() {
		try {
			entityManager.createNativeQuery(
				"UPDATE lead_follow_ups f " +
				"JOIN leads l ON f.lead_id = l.id " +
				"JOIN lead_statuses ls ON l.lead_status_id = ls.id " +
				"SET f.status = 'COMPLETED', f.completed = true, f.completed_at = NOW(), " +
				"    f.remarks = CONCAT(COALESCE(f.remarks, ''), ' | Auto-completed: Lead transitioned to REGISTERED') " +
				"WHERE f.is_deleted = false AND f.completed = false " +
				"  AND f.status IN ('PENDING', 'UPCOMING') " +
				"  AND (UPPER(ls.code) = 'REGISTERED' OR UPPER(ls.name) = 'REGISTERED' " +
				"       OR l.registration_status IN ('COMPLETED_MATCHED', 'MANUALLY_APPROVED'))"
			).executeUpdate();

			entityManager.createNativeQuery(
				"UPDATE leads l " +
				"JOIN lead_statuses ls ON l.lead_status_id = ls.id " +
				"SET l.next_follow_up_date = NULL " +
				"WHERE l.is_deleted = false AND l.next_follow_up_date IS NOT NULL " +
				"  AND (UPPER(ls.code) = 'REGISTERED' OR UPPER(ls.name) = 'REGISTERED' " +
				"       OR l.registration_status IN ('COMPLETED_MATCHED', 'MANUALLY_APPROVED'))"
			).executeUpdate();
			log.info("Cleaned up orphaned active follow-ups for registered leads successfully.");
		} catch (Exception e) {
			log.warn("Non-destructive active follow-up cleanup for registered leads skipped or completed: {}", e.getMessage());
		}
	}

	/**
	 * Ensures live MySQL databases upgraded via Hibernate ddl-auto=update allow NULL
	 * course_id for GLOBAL templates, backfill scope metadata, and replace the legacy
	 * (course_id, message_type) unique constraint with (scope_key, message_type).
	 */
	void migrateCourseWhatsAppGlobalTemplatesSchema() {
		if (entityManager == null) {
			return;
		}
		try {
			jakarta.persistence.Query columnQuery = entityManager.createNativeQuery(
				"SELECT COLUMN_TYPE, IS_NULLABLE " +
				"FROM INFORMATION_SCHEMA.COLUMNS " +
				"WHERE TABLE_SCHEMA = DATABASE() " +
				"  AND TABLE_NAME = 'course_whatsapp_messages' " +
				"  AND COLUMN_NAME = 'course_id'"
			);
			if (columnQuery == null) {
				return;
			}
			List<?> columnRows = columnQuery.getResultList();
			if (columnRows == null || columnRows.isEmpty()) {
				return;
			}

			Object firstRow = columnRows.get(0);
			String columnType = "BINARY(16)";
			String isNullable = "YES";
			if (firstRow instanceof Object[] cols && cols.length >= 2) {
				if (cols[0] != null && !cols[0].toString().isBlank()) {
					columnType = cols[0].toString().trim();
				}
				if (cols[1] != null) {
					isNullable = cols[1].toString().trim();
				}
			}

			if ("NO".equalsIgnoreCase(isNullable)) {
				executeNativeUpdateIfNonNull(
					"ALTER TABLE course_whatsapp_messages MODIFY COLUMN course_id " + columnType + " NULL"
				);
				log.info("Altered course_whatsapp_messages.course_id to NULL ({}) for global WhatsApp templates.", columnType);
			}

			executeNativeUpdateIfNonNull(
				"UPDATE course_whatsapp_messages " +
				"SET template_scope = 'COURSE', " +
				"    scope_key = CASE " +
				"        WHEN CHAR_LENGTH(course_id) = 16 THEN LOWER(INSERT(INSERT(INSERT(INSERT(HEX(course_id), 9, 0, '-'), 14, 0, '-'), 19, 0, '-'), 24, 0, '-')) " +
				"        ELSE LOWER(CAST(course_id AS CHAR(64))) " +
				"    END " +
				"WHERE course_id IS NOT NULL " +
				"  AND (scope_key IS NULL OR scope_key = '' OR template_scope IS NULL OR template_scope = '')"
			);
			executeNativeUpdateIfNonNull(
				"UPDATE course_whatsapp_messages " +
				"SET template_scope = 'GLOBAL', scope_key = 'GLOBAL' " +
				"WHERE course_id IS NULL " +
				"  AND (scope_key IS NULL OR scope_key = '' OR template_scope IS NULL OR template_scope = '')"
			);

			jakarta.persistence.Query indexQuery = entityManager.createNativeQuery(
				"SELECT DISTINCT INDEX_NAME " +
				"FROM INFORMATION_SCHEMA.STATISTICS " +
				"WHERE TABLE_SCHEMA = DATABASE() " +
				"  AND TABLE_NAME = 'course_whatsapp_messages'"
			);
			Set<String> existingIndexes = new HashSet<>();
			if (indexQuery != null) {
				List<?> indexRows = indexQuery.getResultList();
				if (indexRows != null) {
					for (Object idx : indexRows) {
						if (idx != null) {
							existingIndexes.add(idx.toString().toLowerCase(java.util.Locale.ROOT));
						}
					}
				}
			}

			if (existingIndexes.contains("uk_cwm_course_message_type")) {
				// MySQL uses the legacy unique composite index as the FK backing index for course_id;
				// create a standalone non-unique index on course_id before dropping the legacy unique key.
				if (!existingIndexes.contains("idx_cwm_course_id")) {
					executeNativeUpdateIfNonNull(
						"ALTER TABLE course_whatsapp_messages ADD INDEX idx_cwm_course_id (course_id)"
					);
				}
				executeNativeUpdateIfNonNull(
					"ALTER TABLE course_whatsapp_messages DROP INDEX uk_cwm_course_message_type"
				);
				log.info("Dropped legacy unique index uk_cwm_course_message_type on course_whatsapp_messages.");
			}
			if (!existingIndexes.contains("uk_cwm_scope_message_type")) {
				executeNativeUpdateIfNonNull(
					"ALTER TABLE course_whatsapp_messages ADD UNIQUE KEY uk_cwm_scope_message_type (scope_key, message_type)"
				);
				log.info("Created unique index uk_cwm_scope_message_type on course_whatsapp_messages.");
			}
			if (!existingIndexes.contains("idx_cwm_scope_type_enabled")) {
				executeNativeUpdateIfNonNull(
					"ALTER TABLE course_whatsapp_messages ADD INDEX idx_cwm_scope_type_enabled (template_scope, message_type, enabled)"
				);
			}
		} catch (Exception e) {
			log.warn("Non-destructive course_whatsapp_messages global-template migration skipped or completed: {}", e.getMessage());
		}
	}

	private void executeNativeUpdateIfNonNull(String sql) {
		jakarta.persistence.Query query = entityManager.createNativeQuery(sql);
		if (query != null) {
			query.executeUpdate();
		}
	}

	/**
	 * Backfills legacy single-value condition columns on lead_allocation_rules into
	 * the new multi-select join tables idempotently on live MySQL startup.
	 */
	void backfillMultiConditionAllocationRules() {
		if (entityManager == null) {
			return;
		}
		try {
			executeNativeUpdateIfNonNull(
				"INSERT IGNORE INTO lead_allocation_rule_courses (rule_id, course_id) " +
				"SELECT id, course_id FROM lead_allocation_rules WHERE course_id IS NOT NULL"
			);
			executeNativeUpdateIfNonNull(
				"INSERT IGNORE INTO lead_allocation_rule_sources (rule_id, lead_source_id) " +
				"SELECT id, lead_source_id FROM lead_allocation_rules WHERE lead_source_id IS NOT NULL"
			);
			executeNativeUpdateIfNonNull(
				"INSERT IGNORE INTO lead_allocation_rule_grades (rule_id, grade_id) " +
				"SELECT id, grade_id FROM lead_allocation_rules WHERE grade_id IS NOT NULL"
			);
			executeNativeUpdateIfNonNull(
				"INSERT IGNORE INTO lead_allocation_rule_course_types (rule_id, course_type_id) " +
				"SELECT id, course_type_id FROM lead_allocation_rules WHERE course_type_id IS NOT NULL"
			);
			executeNativeUpdateIfNonNull(
				"INSERT IGNORE INTO lead_allocation_rule_streams (rule_id, stream_id) " +
				"SELECT id, stream_id FROM lead_allocation_rules WHERE stream_id IS NOT NULL"
			);
		} catch (Exception e) {
			log.warn("Non-destructive multi-condition allocation rule backfill skipped or completed: {}", e.getMessage());
		}
	}

	private void seedDataCenterStageFieldConfigs() {
		if (dataCenterStageFieldConfigRepository == null) {
			return;
		}
		try {
			// Stage 1: COLLECTED (studentPhone & collectionSource required; fullName & stream optional; compact collection view)
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "studentPhone", "Student Phone Number", "Student Basic Information", true, true, true, 10);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "collectionSource", "Source", "Source & Workflow Information", true, true, true, 20);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "fullName", "Student Name", "Student Basic Information", false, true, true, 30);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "stream", "Stream", "Academic Information", false, true, true, 40);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "city", "City", "Student Basic Information", false, false, false, 50);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "state", "State", "Student Basic Information", false, false, false, 60);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "grade", "Grade", "Academic Information", false, false, false, 70);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COLLECTED, "board", "Board", "Academic Information", false, false, false, 80);

			// Stage 2: VALIDATION (fullName, studentPhone, city, state, stream, board mandatory; school optional)
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "fullName", "Student Name", "Student Basic Information", true, true, true, 10);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "studentPhone", "Student Phone Number", "Student Basic Information", true, true, true, 20);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "city", "City", "Student Basic Information", true, true, true, 30);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "state", "State", "Student Basic Information", true, true, true, 40);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "stream", "Stream", "Academic Information", true, true, true, 50);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "board", "Board", "Academic Information", true, true, true, 60);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "school", "School", "Academic Information", false, true, true, 70);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "parentGuardianPhone", "Parent/Guardian Phone", "Student Basic Information", false, false, false, 80);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "grade", "Grade", "Academic Information", false, false, false, 90);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "course", "Course", "Academic Information", false, false, false, 100);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "program", "Program", "Academic Information", false, false, false, 110);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.VALIDATION, "validationRemarks", "Validation Remarks", "Source & Workflow Information", false, true, true, 120);

			// Stage 3: COMMUNITY (enrichment stage - all optional by default unless Admin marks mandatory)
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "fullName", "Student Name", "Student Basic Information", true, true, true, 10);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "studentPhone", "Student Phone Number", "Student Basic Information", true, true, false, 20);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "alternatePhoneNumber", "Alternate Phone", "Student Basic Information", false, true, true, 30);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "email", "Email Address", "Student Basic Information", false, true, true, 40);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "address", "Address", "Student Basic Information", false, true, true, 50);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "preferredLocation", "Preferred Study Location", "Student Basic Information", false, true, true, 60);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "personalDetails", "Personal Details", "Student Basic Information", false, true, true, 70);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "courseType", "Course Type", "Academic Information", false, true, true, 80);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "course", "Primary Course", "Academic Information", false, true, true, 90);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "interestedCourses", "Course Interests", "Academic Information", false, true, true, 100);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "program", "Program Interests", "Academic Information", false, true, true, 110);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "specialization", "Specialization", "Academic Information", false, true, true, 120);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "school", "School", "Academic Information", false, true, true, 125);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "academicDetails", "Academic Session & Year", "Academic Information", false, true, true, 130);
			seedDcFieldConfig(com.app.datadistribution.enums.DataCenterStage.COMMUNITY, "communityRemarks", "Community Remarks", "Source & Workflow Information", false, true, true, 140);
		} catch (Exception e) {
			log.warn("Non-destructive Data Center stage field config seed skipped or completed: {}", e.getMessage());
		}
	}

	private void seedDcFieldConfig(
			com.app.datadistribution.enums.DataCenterStage stage,
			String fieldKey,
			String fieldLabel,
			String fieldGroup,
			boolean mandatory,
			boolean visible,
			boolean editable,
			int order) {
		if (dataCenterStageFieldConfigRepository.findByStageAndFieldKeyAndIsDeletedFalse(stage, fieldKey).isEmpty()) {
			com.app.datadistribution.entity.DataCenterStageFieldConfig cfg = com.app.datadistribution.entity.DataCenterStageFieldConfig.builder()
					.stage(stage)
					.fieldKey(fieldKey)
					.fieldLabel(fieldLabel)
					.fieldGroup(fieldGroup)
					.mandatoryForCompletion(mandatory)
					.visibleByDefault(visible)
					.editableByDefault(editable)
					.displayOrder(order)
					.build();
			cfg.setCreatedBy("SYSTEM");
			dataCenterStageFieldConfigRepository.save(cfg);
		}
	}

	private void seedDataCenterDistributionConfigs() {
		if (dataCenterStageDistributionConfigRepository == null) {
			return;
		}
		try {
			for (com.app.datadistribution.enums.DataCenterStage stage : List.of(
					com.app.datadistribution.enums.DataCenterStage.VALIDATION,
					com.app.datadistribution.enums.DataCenterStage.COMMUNITY)) {
				if (dataCenterStageDistributionConfigRepository.findByStageAndIsDeletedFalse(stage).isEmpty()) {
					com.app.datadistribution.entity.DataCenterStageDistributionConfig cfg =
							com.app.datadistribution.entity.DataCenterStageDistributionConfig.builder()
									.stage(stage)
									.enabled(false)
									.maxActiveAssignments(50)
									.roundRobinCursor(0)
									.configVersion(1L)
									.build();
					cfg.setCreatedBy("SYSTEM");
					dataCenterStageDistributionConfigRepository.save(cfg);
				}
			}
		} catch (Exception e) {
			log.warn("Non-destructive Data Center distribution config seed skipped or completed: {}", e.getMessage());
		}
	}

	private void seedCrmSettings() {
		try {
			if (crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
					com.app.datadistribution.service.interfaces.ICrmConfigService.KEY_LEAD_AUTO_SWITCHING_DAYS).isEmpty()) {
				com.app.datadistribution.entity.CrmSetting setting = com.app.datadistribution.entity.CrmSetting.builder()
						.settingKey(com.app.datadistribution.service.interfaces.ICrmConfigService.KEY_LEAD_AUTO_SWITCHING_DAYS)
						.settingValue(String.valueOf(com.app.datadistribution.service.interfaces.ICrmConfigService.DEFAULT_LEAD_AUTO_SWITCHING_DAYS))
						.description("Number of days after which a duplicate lead in follow-up status becomes eligible for automatic switching.")
						.build();
				setting.setCreatedBy("SYSTEM");
				crmSettingRepository.save(setting);
				log.info("Seeded default CRM setting {} = {}",
						setting.getSettingKey(), setting.getSettingValue());
			}
			if (crmSettingRepository.findBySettingKeyAndIsDeletedFalse(
					com.app.datadistribution.service.impl.LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED).isEmpty()) {
				com.app.datadistribution.entity.CrmSetting rulesSetting = com.app.datadistribution.entity.CrmSetting.builder()
						.settingKey(com.app.datadistribution.service.impl.LeadAllocationRuleEngineServiceImpl.KEY_RULES_ENGINE_ENABLED)
						.settingValue("true")
						.description("Controls whether the dynamic CRM lead auto-allocation rules engine evaluates incoming unallocated leads.")
						.build();
				rulesSetting.setCreatedBy("SYSTEM");
				crmSettingRepository.save(rulesSetting);
				log.info("Seeded default CRM setting {} = {}",
						rulesSetting.getSettingKey(), rulesSetting.getSettingValue());
			}
		} catch (Exception e) {
			log.warn("Non-destructive CRM settings seed skipped or completed: {}", e.getMessage());
		}
	}
}
