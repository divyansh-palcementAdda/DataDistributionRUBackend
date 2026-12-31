package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.dto.datacenter.*;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.*;
import com.app.datadistribution.enums.*;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.*;
import com.app.datadistribution.service.impl.*;
import com.app.datadistribution.service.interfaces.ILeadService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataCenterWorkflowAndSecurityTest {

    @Mock private DataCenterRecordRepository recordRepository;
    @Mock private DataCenterImportBatchRepository batchRepository;
    @Mock private DataCenterStageHistoryRepository stageHistoryRepository;
    @Mock private DataCenterAuditHistoryRepository auditHistoryRepository;
    @Mock private DataCenterRecordAssignmentRepository assignmentRepository;
    @Mock private DataCenterTransferHistoryRepository transferHistoryRepository;
    @Mock private DataCenterStageFieldConfigRepository stageFieldConfigRepository;
    @Mock private DataCenterUserPermissionRepository userPermissionRepository;
    @Mock private DataCenterStageDistributionConfigRepository distributionConfigRepository;
    @Mock private DataCenterStageParticipantRepository participantRepository;
    @Mock private DataCenterDistributionLogRepository distributionLogRepository;
    @Mock private LeadRepository leadRepository;
    @Mock private LeadStatusHistoryRepository leadStatusHistoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private GradeRepository gradeRepository;
    @Mock private BoardRepository boardRepository;
    @Mock private StreamRepository streamRepository;
    @Mock private CourseTypeRepository courseTypeRepository;
    @Mock private CourseRepository courseRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private LeadSourceRepository leadSourceRepository;
    @Mock private ILeadService leadService;

    private DataCenterAccessService accessService;
    private DataCenterFieldSecurityService fieldSecurityService;
    private DataCenterDistributionService distributionService;
    private DataCenterRecordServiceImpl recordService;
    private DataCenterBulkUploadServiceImpl bulkUploadService;
    private DataCenterTransferServiceImpl transferService;
    private LocationServiceImpl locationService;
    private LeadDeduplicationServiceImpl deduplicationService;

    private User collectorUser;
    private User collectorUser2;
    private User validatorUser;
    private User validatorUser2;
    private User communityUser;
    private User communityUser2;
    private User adminUser;
    private Grade grade12;
    private Board cbseBoard;
    private Stream scienceStream;
    private CourseType ugType;
    private Course btechCourse;
    private Program soetProgram;
    private LeadSource metaSource;
    private LeadSource inactiveSource;

    private Map<UUID, DataCenterRecord> recordStore;
    private List<DataCenterStageHistory> stageHistories;
    private List<DataCenterAuditHistory> auditHistories;
    private List<DataCenterTransferHistory> transferHistories;
    private List<DataCenterUserPermission> userOverrides;
    private Map<UUID, DataCenterImportBatch> batchStore;
    private Map<DataCenterStage, DataCenterStageDistributionConfig> distConfigStore;
    private List<DataCenterStageParticipant> participantStore;
    private List<DataCenterDistributionLog> distLogStore;

    @BeforeEach
    void setUp() {
        recordStore = new LinkedHashMap<>();
        stageHistories = new ArrayList<>();
        auditHistories = new ArrayList<>();
        transferHistories = new ArrayList<>();
        userOverrides = new ArrayList<>();
        batchStore = new LinkedHashMap<>();
        distConfigStore = new EnumMap<>(DataCenterStage.class);
        participantStore = new ArrayList<>();
        distLogStore = new ArrayList<>();

        locationService = new LocationServiceImpl();
        deduplicationService = new LeadDeduplicationServiceImpl(leadRepository, leadStatusHistoryRepository);
        fieldSecurityService = new DataCenterFieldSecurityService(stageFieldConfigRepository);
        accessService = new DataCenterAccessService(userRepository, stageFieldConfigRepository, userPermissionRepository);
        accessService.setFieldSecurityService(fieldSecurityService);

        distributionService = new DataCenterDistributionService(
                distributionConfigRepository, participantRepository, distributionLogRepository,
                recordRepository, assignmentRepository, auditHistoryRepository,
                userPermissionRepository, userRepository, accessService);

        recordService = new DataCenterRecordServiceImpl(
                recordRepository, stageHistoryRepository, auditHistoryRepository, assignmentRepository,
                stageFieldConfigRepository, accessService, fieldSecurityService, deduplicationService,
                locationService, gradeRepository, boardRepository, streamRepository,
                courseTypeRepository, courseRepository, programRepository, userRepository);
        recordService.setLeadSourceRepository(leadSourceRepository);
        recordService.setDistributionService(distributionService);

        bulkUploadService = new DataCenterBulkUploadServiceImpl(
                recordRepository, batchRepository, accessService, recordService, deduplicationService,
                locationService, gradeRepository, boardRepository, streamRepository,
                courseTypeRepository, courseRepository, programRepository);
        bulkUploadService.setLeadSourceRepository(leadSourceRepository);
        bulkUploadService.setDistributionService(distributionService);

        transferService = new DataCenterTransferServiceImpl(
                recordRepository, transferHistoryRepository, leadSourceRepository, accessService, recordService, leadService);

        collectorUser = User.builder().username("collector1").firstName("Col").lastName("One").email("c1@ru.in").active(true).build();
        collectorUser.setId(UUID.randomUUID());
        collectorUser2 = User.builder().username("collector2").firstName("Col").lastName("Two").email("c2@ru.in").active(true).build();
        collectorUser2.setId(UUID.randomUUID());
        validatorUser = User.builder().username("validator1").firstName("Val").lastName("One").email("v1@ru.in").active(true).build();
        validatorUser.setId(UUID.randomUUID());
        validatorUser2 = User.builder().username("validator2").firstName("Val").lastName("Two").email("v2@ru.in").active(true).build();
        validatorUser2.setId(UUID.randomUUID());
        communityUser = User.builder().username("community1").firstName("Com").lastName("One").email("m1@ru.in").active(true).build();
        communityUser.setId(UUID.randomUUID());
        communityUser2 = User.builder().username("community2").firstName("Com").lastName("Two").email("m2@ru.in").active(true).build();
        communityUser2.setId(UUID.randomUUID());
        adminUser = User.builder().username("admin1").firstName("Admin").lastName("User").email("a1@ru.in").active(true).build();
        adminUser.setId(UUID.randomUUID());

        grade12 = Grade.builder().name("12th").code("12").active(true).build();
        grade12.setId(UUID.randomUUID());
        cbseBoard = Board.builder().name("CBSE").code("CBSE").active(true).build();
        cbseBoard.setId(UUID.randomUUID());
        scienceStream = Stream.builder().name("Science").code("SCI").active(true).build();
        scienceStream.setId(UUID.randomUUID());
        ugType = CourseType.builder().name("Undergraduate").status(Status.ACTIVE).build();
        ugType.setId(UUID.randomUUID());
        btechCourse = Course.builder().courseName("B.Tech CS").courseCode("BTECH_CS").courseType(ugType).status(Status.ACTIVE).build();
        btechCourse.setId(UUID.randomUUID());
        soetProgram = Program.builder().name("School of Engineering").code("SOET").status(Status.ACTIVE).build();
        soetProgram.setId(UUID.randomUUID());
        metaSource = LeadSource.builder().name("Meta Ads").code("META_ADS").active(true).build();
        metaSource.setId(UUID.randomUUID());
        inactiveSource = LeadSource.builder().name("Old Expo").code("OLD_EXPO").active(false).build();
        inactiveSource.setId(UUID.randomUUID());

        List<User> allUsersList = List.of(collectorUser, collectorUser2, validatorUser, validatorUser2, communityUser, communityUser2, adminUser);
        for (User u : allUsersList) {
            when(userRepository.findByUsername(u.getUsername())).thenReturn(Optional.of(u));
            when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }
        when(userRepository.findAllNonDeletedWithRoles()).thenReturn(allUsersList);
        when(userRepository.findAllById(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Collection<UUID> ids = inv.getArgument(0);
            return allUsersList.stream().filter(u -> ids.contains(u.getId())).toList();
        });
        when(gradeRepository.findById(grade12.getId())).thenReturn(Optional.of(grade12));
        when(gradeRepository.findAll()).thenReturn(List.of(grade12));
        when(boardRepository.findById(cbseBoard.getId())).thenReturn(Optional.of(cbseBoard));
        when(boardRepository.findAll()).thenReturn(List.of(cbseBoard));
        when(streamRepository.findById(scienceStream.getId())).thenReturn(Optional.of(scienceStream));
        when(streamRepository.findAll()).thenReturn(List.of(scienceStream));
        when(courseTypeRepository.findById(ugType.getId())).thenReturn(Optional.of(ugType));
        when(courseTypeRepository.findAll()).thenReturn(List.of(ugType));
        when(courseRepository.findById(btechCourse.getId())).thenReturn(Optional.of(btechCourse));
        when(courseRepository.findAllByIsDeletedFalse()).thenReturn(List.of(btechCourse));
        when(programRepository.findById(soetProgram.getId())).thenReturn(Optional.of(soetProgram));
        when(programRepository.findByIsDeletedFalseOrderByNameAsc()).thenReturn(List.of(soetProgram));
        when(leadSourceRepository.findById(metaSource.getId())).thenReturn(Optional.of(metaSource));
        when(leadSourceRepository.findById(inactiveSource.getId())).thenReturn(Optional.of(inactiveSource));
        when(leadSourceRepository.findAll()).thenReturn(List.of(metaSource, inactiveSource));
        when(leadSourceRepository.findByNameIgnoreCaseAndIsDeletedFalse(anyString())).thenAnswer(inv -> {
            String n = inv.getArgument(0);
            return List.of(metaSource, inactiveSource).stream()
                    .filter(s -> !s.isDeleted() && n.equalsIgnoreCase(s.getName()))
                    .findFirst();
        });
        when(leadSourceRepository.findByCodeIgnoreCaseAndIsDeletedFalse(anyString())).thenAnswer(inv -> {
            String c = inv.getArgument(0);
            return List.of(metaSource, inactiveSource).stream()
                    .filter(s -> !s.isDeleted() && c.equalsIgnoreCase(s.getCode()))
                    .findFirst();
        });

        when(recordRepository.countActiveValidationWorkloadByUserId(any(UUID.class))).thenAnswer(inv -> {
            UUID uid = inv.getArgument(0);
            return recordStore.values().stream()
                    .filter(r -> !r.isDeleted()
                            && r.getCurrentAssignedUser() != null
                            && uid.equals(r.getCurrentAssignedUser().getId())
                            && (r.getCurrentStage() == DataCenterStage.COLLECTED || r.getCurrentStage() == DataCenterStage.VALIDATION)
                            && r.getValidationStatus() == DataCenterValidationStatus.PENDING)
                    .count();
        });
        when(recordRepository.countActiveCommunityWorkloadByUserId(any(UUID.class))).thenAnswer(inv -> {
            UUID uid = inv.getArgument(0);
            return recordStore.values().stream()
                    .filter(r -> !r.isDeleted()
                            && r.getCurrentAssignedUser() != null
                            && uid.equals(r.getCurrentAssignedUser().getId())
                            && r.getCurrentStage() == DataCenterStage.COMMUNITY
                            && r.getValidationStatus() == DataCenterValidationStatus.VALIDATED
                            && !r.isTransferredToLead()
                            && (r.getCommunityStatus() == DataCenterCommunityStatus.PENDING
                                || r.getCommunityStatus() == DataCenterCommunityStatus.IN_PROGRESS))
                    .count();
        });

        when(distributionConfigRepository.findByStageForUpdate(any(DataCenterStage.class)))
                .thenAnswer(inv -> Optional.ofNullable(distConfigStore.get(inv.getArgument(0))).filter(c -> !c.isDeleted()));
        when(distributionConfigRepository.findByStageAndIsDeletedFalse(any(DataCenterStage.class)))
                .thenAnswer(inv -> Optional.ofNullable(distConfigStore.get(inv.getArgument(0))).filter(c -> !c.isDeleted()));
        when(distributionConfigRepository.save(any(DataCenterStageDistributionConfig.class))).thenAnswer(inv -> persistDistConfig(inv.getArgument(0)));
        when(distributionConfigRepository.saveAndFlush(any(DataCenterStageDistributionConfig.class))).thenAnswer(inv -> persistDistConfig(inv.getArgument(0)));

        when(participantRepository.findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(any(DataCenterStage.class)))
                .thenAnswer(inv -> {
                    DataCenterStage st = inv.getArgument(0);
                    return participantStore.stream()
                            .filter(p -> !p.isDeleted() && p.getStage() == st)
                            .sorted(Comparator.comparingInt(p -> p.getSortOrder() != null ? p.getSortOrder() : 0))
                            .toList();
                });
        when(participantRepository.findByUserIdAndIsDeletedFalse(any(UUID.class))).thenAnswer(inv -> {
            UUID uid = inv.getArgument(0);
            return participantStore.stream()
                    .filter(p -> !p.isDeleted() && p.getUser() != null && uid.equals(p.getUser().getId()))
                    .toList();
        });
        when(participantRepository.findByStageAndUserId(any(DataCenterStage.class), any(UUID.class))).thenAnswer(inv -> {
            DataCenterStage st = inv.getArgument(0);
            UUID uid = inv.getArgument(1);
            return participantStore.stream()
                    .filter(p -> p.getStage() == st && p.getUser() != null && uid.equals(p.getUser().getId()))
                    .findFirst();
        });
        when(participantRepository.save(any(DataCenterStageParticipant.class))).thenAnswer(inv -> {
            DataCenterStageParticipant p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            participantStore.removeIf(x -> x.getId().equals(p.getId()));
            participantStore.add(p);
            return p;
        });

        when(distributionLogRepository.save(any(DataCenterDistributionLog.class))).thenAnswer(inv -> {
            DataCenterDistributionLog l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            distLogStore.add(l);
            return l;
        });
        when(distributionLogRepository.findByIsDeletedFalseOrderByAttemptTimestampDesc(any(Pageable.class)))
                .thenAnswer(inv -> new PageImpl<>(distLogStore));
        when(distributionLogRepository.findByStageAndIsDeletedFalseOrderByAttemptTimestampDesc(any(DataCenterStage.class), any(Pageable.class)))
                .thenAnswer(inv -> {
                    DataCenterStage st = inv.getArgument(0);
                    return new PageImpl<>(distLogStore.stream().filter(l -> l.getStage() == st).toList());
                });

        when(recordRepository.save(any(DataCenterRecord.class))).thenAnswer(inv -> persistRecord(inv.getArgument(0)));
        when(recordRepository.saveAndFlush(any(DataCenterRecord.class))).thenAnswer(inv -> persistRecord(inv.getArgument(0)));
        when(recordRepository.findByIdAndIsDeletedFalse(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(recordStore.get(inv.getArgument(0))).filter(r -> !r.isDeleted()));
        when(recordRepository.findByIdForUpdate(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(recordStore.get(inv.getArgument(0))).filter(r -> !r.isDeleted()));
        when(recordRepository.findByNormalizedPhone(anyString())).thenAnswer(inv -> {
            String phone = inv.getArgument(0);
            return recordStore.values().stream().filter(r -> phone.equals(r.getNormalizedPhone())).findFirst();
        });
        when(recordRepository.existsByNormalizedPhoneAndIdNot(anyString(), any(UUID.class))).thenAnswer(inv -> {
            String phone = inv.getArgument(0);
            UUID excludeId = inv.getArgument(1);
            return recordStore.values().stream()
                    .anyMatch(r -> phone.equals(r.getNormalizedPhone()) && !excludeId.equals(r.getId()));
        });
        when(recordRepository.findByNormalizedPhoneInAndIsDeletedFalse(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Collection<String> phones = inv.getArgument(0);
            return recordStore.values().stream()
                    .filter(r -> !r.isDeleted() && phones.contains(r.getNormalizedPhone()))
                    .toList();
        });

        when(batchRepository.save(any(DataCenterImportBatch.class))).thenAnswer(inv -> {
            DataCenterImportBatch b = inv.getArgument(0);
            if (b.getId() == null) b.setId(UUID.randomUUID());
            batchStore.put(b.getId(), b);
            return b;
        });
        when(batchRepository.findByIdAndIsDeletedFalse(any(UUID.class)))
                .thenAnswer(inv -> Optional.ofNullable(batchStore.get(inv.getArgument(0))));

        when(stageHistoryRepository.save(any(DataCenterStageHistory.class))).thenAnswer(inv -> {
            DataCenterStageHistory h = inv.getArgument(0);
            if (h.getId() == null) h.setId(UUID.randomUUID());
            stageHistories.add(h);
            return h;
        });
        when(stageHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByChangedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> {
                    UUID rid = inv.getArgument(0);
                    return stageHistories.stream().filter(h -> rid.equals(h.getRecord().getId())).toList();
                });

        when(auditHistoryRepository.save(any(DataCenterAuditHistory.class))).thenAnswer(inv -> {
            DataCenterAuditHistory a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            auditHistories.add(a);
            return a;
        });
        when(auditHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByActionAtDesc(any(UUID.class)))
                .thenAnswer(inv -> {
                    UUID rid = inv.getArgument(0);
                    return auditHistories.stream().filter(a -> rid.equals(a.getRecord().getId())).toList();
                });

        when(transferHistoryRepository.save(any(DataCenterTransferHistory.class))).thenAnswer(inv -> {
            DataCenterTransferHistory t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            transferHistories.add(t);
            return t;
        });
        when(transferHistoryRepository.findByRecordIdAndIsDeletedFalseOrderByAttemptedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> {
                    UUID rid = inv.getArgument(0);
                    return transferHistories.stream().filter(t -> rid.equals(t.getRecord().getId())).toList();
                });

        when(userPermissionRepository.findByUserIdAndIsDeletedFalse(any(UUID.class))).thenAnswer(inv -> {
            UUID uid = inv.getArgument(0);
            return userOverrides.stream().filter(o -> !o.isDeleted() && uid.equals(o.getUser().getId())).toList();
        });
        when(userPermissionRepository.findByIsDeletedFalse()).thenAnswer(inv ->
                userOverrides.stream().filter(o -> !o.isDeleted()).toList());
        when(userPermissionRepository.findByUserIdAndPermissionNameIgnoreCaseAndIsDeletedFalse(any(UUID.class), anyString()))
                .thenAnswer(inv -> {
                    UUID uid = inv.getArgument(0);
                    String pname = inv.getArgument(1);
                    return userOverrides.stream()
                            .filter(o -> !o.isDeleted() && uid.equals(o.getUser().getId()) && pname.equalsIgnoreCase(o.getPermissionName()))
                            .findFirst();
                });
        when(userPermissionRepository.findByUserIdAndPermissionNameIgnoreCase(any(UUID.class), anyString()))
                .thenAnswer(inv -> {
                    UUID uid = inv.getArgument(0);
                    String pname = inv.getArgument(1);
                    return userOverrides.stream()
                            .filter(o -> uid.equals(o.getUser().getId()) && pname.equalsIgnoreCase(o.getPermissionName()))
                            .findFirst();
                });
        when(userPermissionRepository.save(any(DataCenterUserPermission.class))).thenAnswer(inv -> {
            DataCenterUserPermission ov = inv.getArgument(0);
            if (ov.getId() == null) ov.setId(UUID.randomUUID());
            userOverrides.removeIf(x -> x.getId().equals(ov.getId()));
            userOverrides.add(ov);
            return ov;
        });
        when(userPermissionRepository.saveAll(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Collection<DataCenterUserPermission> list = inv.getArgument(0);
            List<DataCenterUserPermission> saved = new ArrayList<>();
            for (DataCenterUserPermission ov : list) {
                if (ov.getId() == null) ov.setId(UUID.randomUUID());
                userOverrides.removeIf(x -> x.getId().equals(ov.getId()));
                userOverrides.add(ov);
                saved.add(ov);
            }
            return saved;
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private DataCenterRecord persistRecord(DataCenterRecord r) {
        if (r.getId() == null) r.setId(UUID.randomUUID());
        recordStore.put(r.getId(), r);
        return r;
    }

    private DataCenterStageDistributionConfig persistDistConfig(DataCenterStageDistributionConfig c) {
        if (c.getId() == null) c.setId(UUID.randomUUID());
        distConfigStore.put(c.getStage(), c);
        return c;
    }

    private void authenticateAs(User user, String... perms) {
        List<SimpleGrantedAuthority> auths = Arrays.stream(perms)
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getUsername(), "N/A", auths));
    }

    private void authenticateAsCollector(User user) {
        authenticateAs(user,
                "ROLE_DATA_COLLECTION",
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
                PermissionType.DC_FIELD_COLLECTION_SOURCE_WRITE.name());
    }

    private void authenticateAsValidator() {
        authenticateAs(validatorUser,
                "ROLE_DATA_VALIDATION",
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
                PermissionType.DC_FIELD_CITY_READ.name(),
                PermissionType.DC_FIELD_CITY_WRITE.name(),
                PermissionType.DC_FIELD_STATE_READ.name(),
                PermissionType.DC_FIELD_STATE_WRITE.name(),
                PermissionType.DC_FIELD_GRADE_READ.name(),
                PermissionType.DC_FIELD_BOARD_READ.name(),
                PermissionType.DC_FIELD_BOARD_WRITE.name(),
                PermissionType.DC_FIELD_STREAM_READ.name(),
                PermissionType.DC_FIELD_STREAM_WRITE.name(),
                PermissionType.DC_FIELD_SCHOOL_READ.name(),
                PermissionType.DC_FIELD_SCHOOL_WRITE.name(),
                PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name(),
                PermissionType.DC_FIELD_VALIDATION_REMARKS_WRITE.name());
    }

    private void authenticateAsCommunity() {
        authenticateAs(communityUser,
                "ROLE_DATA_COMMUNITY",
                PermissionType.DATA_CENTER_DASHBOARD_VIEW.name(),
                PermissionType.DATA_CENTER_VIEW_COMMUNITY.name(),
                PermissionType.DATA_CENTER_UPDATE_COMMUNITY_DATA.name(),
                PermissionType.DATA_CENTER_MARK_COMMUNITY.name(),
                PermissionType.DATA_CENTER_VIEW_COMMUNITY_STATS.name(),
                PermissionType.DC_FIELD_FULL_NAME_READ.name(),
                PermissionType.DC_FIELD_STUDENT_PHONE_READ.name(),
                PermissionType.DC_FIELD_EMAIL_READ.name(),
                PermissionType.DC_FIELD_EMAIL_WRITE.name(),
                PermissionType.DC_FIELD_CITY_READ.name(),
                PermissionType.DC_FIELD_STATE_READ.name(),
                PermissionType.DC_FIELD_PREFERRED_LOCATION_READ.name(),
                PermissionType.DC_FIELD_PREFERRED_LOCATION_WRITE.name(),
                PermissionType.DC_FIELD_COURSE_READ.name(),
                PermissionType.DC_FIELD_COURSE_WRITE.name(),
                PermissionType.DC_FIELD_PROGRAM_READ.name(),
                PermissionType.DC_FIELD_PROGRAM_WRITE.name(),
                PermissionType.DC_FIELD_COMMUNITY_REMARKS_READ.name(),
                PermissionType.DC_FIELD_COMMUNITY_REMARKS_WRITE.name(),
                PermissionType.DC_FIELD_VALIDATION_REMARKS_READ.name());
    }

    private void authenticateAsAdmin() {
        List<String> allPerms = new ArrayList<>();
        allPerms.add("ROLE_ADMIN");
        for (PermissionType pt : PermissionType.values()) {
            allPerms.add(pt.name());
        }
        authenticateAs(adminUser, allPerms.toArray(new String[0]));
    }

    @Test
    @DisplayName("Collection Stage: phone-only/partial/full accepted, missing/invalid rejected, normalized duplicates blocked")
    void testCollectionCreateValidationAndNormalizedDuplicates() throws Exception {
        authenticateAsCollector(collectorUser);

        // Phone-only + mandatory active Source record accepted cleanly
        DataCenterRecordResponse phoneOnly = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876543210")
                .sourceId(metaSource.getId())
                .build());
        assertEquals(DataCenterStage.COLLECTED, phoneOnly.getCurrentStage());
        assertEquals("9876543210", phoneOnly.getNormalizedPhone());
        assertEquals("Meta Ads", phoneOnly.getCollectionSource());
        assertNotNull(phoneOnly.getSource());
        assertNull(phoneOnly.getFullName());

        // Missing Source rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("9876543299").build()));

        // Inactive or non-existent Source rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("9876543299").sourceId(inactiveSource.getId()).build()));
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("9876543299").collectionSource("Non Existent Source").build()));

        // Missing phone rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().fullName("No Phone").sourceId(metaSource.getId()).build()));

        // Invalid phone rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("12345").sourceId(metaSource.getId()).build()));

        // Duplicate normalized phone (+91 prefix) rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("+91 98765-43210").sourceId(metaSource.getId()).build()));

        // No Leads created during Data Center Collection
        verify(leadService, never()).create(any());
        verify(leadRepository, never()).save(any());
    }

    @Test
    @DisplayName("Collection Bulk Upload: supports phone-only and partial Excel, flags duplicates/errors, creates COLLECTED only")
    void testBulkUploadPreviewExecuteAndErrorReport() throws Exception {
        authenticateAsCollector(collectorUser);

        // Existing record to trigger DB duplicate check
        recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9999900000").sourceId(metaSource.getId()).build());

        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row h = sheet.createRow(0);
            h.createCell(0).setCellValue("Student Phone Number");
            h.createCell(1).setCellValue("Source");
            h.createCell(2).setCellValue("Student Name");
            h.createCell(3).setCellValue("Stream");

            // Row 2: Phone-only + active Source valid
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("9811111111");
            r1.createCell(1).setCellValue("Meta Ads");

            // Row 3: Partial valid with active Source & Stream
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("+91 9822222222");
            r2.createCell(1).setCellValue("META_ADS");
            r2.createCell(2).setCellValue("Rahul Sharma");
            r2.createCell(3).setCellValue("Science");

            // Row 4: Duplicate existing normalized phone
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("09999900000");
            r3.createCell(1).setCellValue("Meta Ads");

            // Row 5: Invalid/unmatched Source rejected with row-level error
            Row r4 = sheet.createRow(4);
            r4.createCell(0).setCellValue("9833333333");
            r4.createCell(1).setCellValue("Invalid Unknown Source");

            wb.write(out);
            xlsxBytes = out.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile(
                "file", "collection.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsxBytes);

        DataCenterBulkImportResponse preview = bulkUploadService.previewBulkUpload(file, null);
        assertEquals(4, preview.getTotalRows());
        assertEquals(2, preview.getAcceptedRows());
        assertEquals(1, preview.getDuplicateRows());
        assertEquals(1, preview.getFailedRows());

        DataCenterBulkImportResponse executed = bulkUploadService.executeBulkUpload(file, null, "Camp-A", null);
        assertNotNull(executed.getBatchId());
        assertEquals(2, executed.getAcceptedRows());
        assertEquals(1, executed.getDuplicateRows());
        assertEquals(1, executed.getFailedRows());

        // Verify downloaded template contains strictly 4 stage-1 columns
        byte[] tpl = bulkUploadService.downloadTemplate();
        assertTrue(tpl.length > 100);
        try (XSSFWorkbook tplWb = new XSSFWorkbook(new java.io.ByteArrayInputStream(tpl))) {
            Row hdr = tplWb.getSheetAt(0).getRow(0);
            assertEquals(4, hdr.getLastCellNum());
            assertEquals("Student Phone Number *", hdr.getCell(0).getStringCellValue());
            assertEquals("Source *", hdr.getCell(1).getStringCellValue());
            assertEquals("Student Name", hdr.getCell(2).getStringCellValue());
            assertEquals("Stream", hdr.getCell(3).getStringCellValue());
        }

        // Download error CSV includes both duplicate and validation error
        String errorCsv = bulkUploadService.exportBatchErrorsCsv(executed.getBatchId());
        assertTrue(errorCsv.contains("DUPLICATE"));
        assertTrue(errorCsv.contains("VALIDATION_ERROR"));

        // Verify template generation works
        assertTrue(bulkUploadService.downloadTemplate().length > 100);
        // Strictly NO Leads created
        verify(leadService, never()).create(any());
    }

    @Test
    @DisplayName("Validation Stage: mandatory fields, State/City sync, parent->student phone audit, VALIDATED/WRONG_NUMBER/BAD")
    void testValidationStageMandatoryFieldsPhoneSwapAndOutcomes() throws Exception {
        authenticateAsCollector(collectorUser);
        // Assign collected records to validatorUser to simulate Validator ownership
        DataCenterRecordResponse recResp = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876500001")
                .sourceId(metaSource.getId())
                .build());
        recordStore.get(recResp.getId()).setCurrentAssignedUser(validatorUser);

        authenticateAsValidator();

        // Incomplete record cannot be marked VALIDATED
        assertThrows(BadRequestException.class, () -> recordService.applyValidationOutcome(
                recResp.getId(),
                DataCenterValidationDecisionRequest.builder()
                        .outcome(DataCenterValidationStatus.VALIDATED)
                        .updates(DataCenterRecordRequest.builder().fullName("Pooja").build())
                        .build()));

        // Mismatched City & State rejected
        assertThrows(BadRequestException.class, () -> recordService.updateValidationRecord(
                recResp.getId(),
                DataCenterRecordRequest.builder()
                        .state("Madhya Pradesh")
                        .city("Jaipur")
                        .build()));

        // Valid replacement of parent number with student's own number + all mandatory fields -> moves to COMMUNITY
        DataCenterRecordResponse validated = recordService.applyValidationOutcome(
                recResp.getId(),
                DataCenterValidationDecisionRequest.builder()
                        .outcome(DataCenterValidationStatus.VALIDATED)
                        .validationRemarks("Spoke to parent first, confirmed student phone")
                        .updates(DataCenterRecordRequest.builder()
                                .fullName("Pooja Verma")
                                .phoneOwnershipType(DataCenterPhoneOwnership.PARENT_GUARDIAN)
                                .studentPhone("9876500099")
                                .state("Madhya Pradesh")
                                .city("Indore")
                                .boardId(cbseBoard.getId())
                                .streamId(scienceStream.getId())
                                .build())
                        .build());

        DataCenterRecord stored = recordStore.get(recResp.getId());
        assertEquals(DataCenterStage.COMMUNITY, stored.getCurrentStage());
        assertEquals(DataCenterValidationStatus.VALIDATED, stored.getValidationStatus());
        assertEquals("9876500001", stored.getOriginalCollectedPhone());
        assertEquals("9876500001", stored.getParentGuardianPhone());
        assertEquals("9876500099", stored.getNormalizedPhone());
        assertTrue(auditHistories.stream().anyMatch(a -> a.getActionType() == DataCenterAuditActionType.PHONE_CHANGED));
        assertNotNull(validated);

        // WRONG_NUMBER and BAD preserve record without deleting
        authenticateAsCollector(collectorUser);
        DataCenterRecordResponse rec2 = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876500002").sourceId(metaSource.getId()).build());
        DataCenterRecordResponse rec3 = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876500003").sourceId(metaSource.getId()).build());
        recordStore.get(rec2.getId()).setCurrentAssignedUser(validatorUser);
        recordStore.get(rec3.getId()).setCurrentAssignedUser(validatorUser);

        authenticateAsValidator();
        recordService.applyValidationOutcome(rec2.getId(), DataCenterValidationDecisionRequest.builder()
                .outcome(DataCenterValidationStatus.WRONG_NUMBER)
                .rejectionReason("Switched off / wrong person")
                .build());
        assertEquals(DataCenterValidationStatus.WRONG_NUMBER, recordStore.get(rec2.getId()).getValidationStatus());
        assertEquals(DataCenterStage.VALIDATION, recordStore.get(rec2.getId()).getCurrentStage());

        recordService.applyValidationOutcome(rec3.getId(), DataCenterValidationDecisionRequest.builder()
                .outcome(DataCenterValidationStatus.BAD)
                .rejectionReason("Currently in 10th")
                .build());
        assertEquals(DataCenterValidationStatus.BAD, recordStore.get(rec3.getId()).getValidationStatus());
        assertFalse(recordStore.get(rec3.getId()).isDeleted());
    }

    @Test
    @DisplayName("Stage Isolation, Field-Level Permissions, Export Stripping, & Per-User Overrides")
    void testStageIsolationFieldSecurityAndUserOverrides() throws Exception {
        // Setup record owned by collector1 in COMMUNITY stage
        authenticateAsCollector(collectorUser);
        DataCenterRecordResponse created = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9777700001")
                .fullName("Ananya Singh")
                .sourceId(metaSource.getId())
                .build());
        DataCenterRecord rec = recordStore.get(created.getId());
        rec.setValidationRemarks("Internal validation call note");
        rec.setCommunityRemarks("Internal community enrichment note");
        rec.setEmail("ananya@test.com");

        // Another collector cannot read collector1's record
        authenticateAsCollector(collectorUser2);
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(rec.getId()));

        // Collector1 CAN view own COLLECTED record, but hidden validation/community/email fields are stripped!
        authenticateAsCollector(collectorUser);
        DataCenterRecordResponse colView = recordService.getRecordById(rec.getId());
        assertNull(colView.getValidationRemarks());
        assertNull(colView.getCommunityRemarks());
        assertNull(colView.getEmail());

        // Collector1 cannot write email (unauthorized field write)
        assertThrows(UnauthorizedException.class, () -> recordService.updateCollectedRecord(
                rec.getId(), DataCenterRecordRequest.builder().email("hack@test.com").build()));

        // Community user CANNOT view raw COLLECTED record
        authenticateAsCommunity();
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(rec.getId()));

        // Assign to validatorUser and move record to COMMUNITY stage via validator
        rec.setCurrentAssignedUser(validatorUser);
        authenticateAsValidator();
        recordService.applyValidationOutcome(rec.getId(), DataCenterValidationDecisionRequest.builder()
                .outcome(DataCenterValidationStatus.VALIDATED)
                .updates(DataCenterRecordRequest.builder()
                        .fullName("Ananya Singh")
                        .studentPhone("9777700001")
                        .state("Madhya Pradesh")
                        .city("Indore")
                        .boardId(cbseBoard.getId())
                        .streamId(scienceStream.getId())
                        .build())
                .build());

        // Assign to communityUser for strict ownership isolation check
        rec.setCurrentAssignedUser(communityUser);

        // Now Validator CANNOT access COMMUNITY record
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(rec.getId()));

        // Original Collector CANNOT access COMMUNITY record
        authenticateAsCollector(collectorUser);
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(rec.getId()));

        // Per-user override: Admin grants DC_FIELD_COMMUNITY_REMARKS_READ to validatorUser? Wait - test override on communityUser REVOKE email read!
        authenticateAsAdmin();
        accessService.updateUserPermissionOverrides(DataCenterUserPermissionOverrideRequest.builder()
                .userId(communityUser.getId())
                .overrides(List.of(DataCenterUserPermissionOverrideRequest.PermissionOverrideItem.builder()
                        .permissionName(PermissionType.DC_FIELD_EMAIL_READ.name())
                        .grantType("REVOKE")
                        .build()))
                .build());

        authenticateAsCommunity();
        DataCenterRecordResponse comViewRevokedEmail = recordService.getRecordById(rec.getId());
        assertNull(comViewRevokedEmail.getEmail(), "Revoked field permission must strip email from Community API response");
        assertNotNull(comViewRevokedEmail.getCommunityRemarks());

        // Field-filtered CSV export honors permissions
        when(recordRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(rec)));
        authenticateAsCollector(collectorUser);
        userOverrides.add(DataCenterUserPermission.builder()
                .user(collectorUser).permissionName(PermissionType.DATA_CENTER_EXPORT.name()).grantType("GRANT").build());
        String csv = recordService.exportRecordsCsv(DataCenterStage.COLLECTED, null, null, null);
        assertFalse(csv.contains("Validation Remarks"));
        assertFalse(csv.contains("Community Remarks"));
    }

    @Test
    @DisplayName("Community Completion & Controlled Lead Transfer: creates RAW lead, handles failure safely, and enforces idempotency")
    void testCommunityCompletionAndControlledLeadTransfer() throws Exception {
        authenticateAsCollector(collectorUser);
        DataCenterRecordResponse created = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9666600001")
                .sourceId(metaSource.getId())
                .build());
        recordStore.get(created.getId()).setCurrentAssignedUser(validatorUser);

        authenticateAsValidator();
        recordService.applyValidationOutcome(created.getId(), DataCenterValidationDecisionRequest.builder()
                .outcome(DataCenterValidationStatus.VALIDATED)
                .updates(DataCenterRecordRequest.builder()
                        .fullName("Karan Mehta")
                        .studentPhone("9666600001")
                        .state("Madhya Pradesh")
                        .city("Indore")
                        .boardId(cbseBoard.getId())
                        .streamId(scienceStream.getId())
                        .build())
                .build());

        recordStore.get(created.getId()).setCurrentAssignedUser(communityUser);
        authenticateAsCommunity();
        DataCenterRecordResponse completed = recordService.markCommunityComplete(created.getId(),
                DataCenterCommunityCompletionRequest.builder()
                        .communityRemarks("Interested in B.Tech CS")
                        .updates(DataCenterRecordRequest.builder()
                                .email("karan@ru.ac.in")
                                .preferredStudyState("Madhya Pradesh")
                                .preferredStudyCity("Indore")
                                .courseId(btechCourse.getId())
                                .programIds(List.of(soetProgram.getId()))
                                .build())
                        .build());

        assertEquals(DataCenterCommunityStatus.COMPLETED, completed.getCommunityStatus());
        assertFalse(completed.isTransferredToLead());
        verify(leadService, never()).create(any());

        // Transfer failure preserves record & records FAILED history
        authenticateAsAdmin();
        when(leadService.create(any(LeadRequest.class)))
                .thenThrow(new BadRequestException("Simulated transient Lead service failure"));

        assertThrows(BadRequestException.class, () -> transferService.transferToLeads(
                created.getId(), DataCenterTransferRequest.builder().leadSourceId(metaSource.getId()).build()));
        assertFalse(recordStore.get(created.getId()).isTransferredToLead());
        assertTrue(transferHistories.stream().anyMatch(t -> "FAILED".equals(t.getTransferStatus())));

        // Retry succeeds cleanly and delegates to canonical LeadService.create
        UUID leadUuid = UUID.randomUUID();
        when(leadService.create(any(LeadRequest.class))).thenAnswer(inv -> {
            LeadRequest lr = inv.getArgument(0);
            assertNull(lr.getAssignedToUserId(), "Transferred lead must enter as unallocated RAW / rule-evaluated");
            assertEquals(List.of(metaSource.getId()), lr.getLeadSourceIds());
            return LeadResponse.builder().id(leadUuid).leadCode("LEAD-DC-001").creationOutcome("CREATED").build();
        });

        DataCenterTransferResponse transferResp = transferService.transferToLeads(
                created.getId(), DataCenterTransferRequest.builder().leadSourceId(metaSource.getId()).build());
        assertTrue(transferResp.isTransferred());
        assertEquals("SUCCESS", transferResp.getTransferStatus());
        assertEquals("LEAD-DC-001", transferResp.getLeadCode());
        assertEquals(DataCenterCommunityStatus.TRANSFERRED, recordStore.get(created.getId()).getCommunityStatus());

        // Repeated transfer click is idempotent (LeadService.create still called only once on retry)
        DataCenterTransferResponse idempotentResp = transferService.transferToLeads(
                created.getId(), DataCenterTransferRequest.builder().leadSourceId(metaSource.getId()).build());
        assertEquals("ALREADY_TRANSFERRED", idempotentResp.getTransferStatus());
        assertEquals(leadUuid, idempotentResp.getLeadId());
        verify(leadService, times(2)).create(any(LeadRequest.class)); // 1 failed + 1 succeeded, NOT 3
    }

    @Test
    @DisplayName("User permission summary and multi-user bulk GRANT_ALL / PARTIALLY_GRANTED / REVOKE_ALL workflow")
    void testUserPermissionSummaryAndBulkOverrides() throws Exception {
        // Initially zero grants on all 7 test users
        List<DataCenterUserAccessSummaryRow> initialSummary = accessService.getAllUsersPermissionSummary();
        assertEquals(7, initialSummary.size());
        assertTrue(initialSummary.stream().allMatch(row -> "NO_GRANTS".equals(row.getGrantStatus())));

        // Bulk GRANT_ALL for collector1 and collector2 simultaneously
        List<DataCenterUserAccessSummaryRow> grantedSummary = accessService.updateBulkUserPermissionOverrides(
                DataCenterBulkUserPermissionOverrideRequest.builder()
                        .userIds(List.of(collectorUser.getId(), collectorUser2.getId()))
                        .bulkAction("GRANT_ALL")
                        .build());

        DataCenterUserAccessSummaryRow c1Row = grantedSummary.stream()
                .filter(r -> r.getUserId().equals(collectorUser.getId())).findFirst().orElseThrow();
        DataCenterUserAccessSummaryRow c2Row = grantedSummary.stream()
                .filter(r -> r.getUserId().equals(collectorUser2.getId())).findFirst().orElseThrow();
        assertEquals("ALL_GRANTED", c1Row.getGrantStatus());
        assertEquals("ALL_GRANTED", c2Row.getGrantStatus());
        assertEquals(c1Row.getTotalPermissions(), c1Row.getEffectiveGrantedCount());

        // Partial grant on validator1
        accessService.updateUserPermissionOverrides(DataCenterUserPermissionOverrideRequest.builder()
                .userId(validatorUser.getId())
                .overrides(List.of(DataCenterUserPermissionOverrideRequest.PermissionOverrideItem.builder()
                        .permissionName(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name())
                        .grantType("GRANT")
                        .build()))
                .build());

        // Revoke all for collector2
        List<DataCenterUserAccessSummaryRow> afterRevoke = accessService.updateBulkUserPermissionOverrides(
                DataCenterBulkUserPermissionOverrideRequest.builder()
                        .userIds(List.of(collectorUser2.getId()))
                        .bulkAction("REVOKE_ALL")
                        .build());

        DataCenterUserAccessSummaryRow valRow = afterRevoke.stream()
                .filter(r -> r.getUserId().equals(validatorUser.getId())).findFirst().orElseThrow();
        DataCenterUserAccessSummaryRow c2Revoked = afterRevoke.stream()
                .filter(r -> r.getUserId().equals(collectorUser2.getId())).findFirst().orElseThrow();
        assertEquals("PARTIALLY_GRANTED", valRow.getGrantStatus());
        assertEquals("NO_GRANTS", c2Revoked.getGrantStatus());
        assertEquals(0, c2Revoked.getEffectiveGrantedCount());
    }

    @Test
    @DisplayName("Validation Stage Enforcement: rejects missing Name, Phone, State, City, Board, Stream, invalid City/State, or dynamic required field without transition")
    void testValidationMandatoryFieldsIndividualEnforcement() throws Exception {
        authenticateAsValidator();

        List<DataCenterRecord> incompleteCases = List.of(
                // 1. Missing Student Name
                DataCenterRecord.builder().recordCode("DC-M1").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .studentPhone("9111110001").normalizedPhone("9111110001").state("Madhya Pradesh").city("Indore")
                        .board(cbseBoard).stream(scienceStream).build(),
                // 2. Missing / Invalid Phone (< 10 digits)
                DataCenterRecord.builder().recordCode("DC-M2").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("12345").normalizedPhone("12345").state("Madhya Pradesh").city("Indore")
                        .board(cbseBoard).stream(scienceStream).build(),
                // 3. Missing State (City also omitted)
                DataCenterRecord.builder().recordCode("DC-M3").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("9111110003").normalizedPhone("9111110003")
                        .board(cbseBoard).stream(scienceStream).build(),
                // 4. Missing City (State selected)
                DataCenterRecord.builder().recordCode("DC-M4").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("9111110004").normalizedPhone("9111110004").state("Madhya Pradesh")
                        .board(cbseBoard).stream(scienceStream).build(),
                // 5. Missing Board
                DataCenterRecord.builder().recordCode("DC-M5").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("9111110005").normalizedPhone("9111110005").state("Madhya Pradesh").city("Indore")
                        .stream(scienceStream).build(),
                // 6. Missing Stream
                DataCenterRecord.builder().recordCode("DC-M6").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("9111110006").normalizedPhone("9111110006").state("Madhya Pradesh").city("Indore")
                        .board(cbseBoard).build(),
                // 7. Invalid City/State pair
                DataCenterRecord.builder().recordCode("DC-M7").currentStage(DataCenterStage.VALIDATION)
                        .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .fullName("Test Student").studentPhone("9111110007").normalizedPhone("9111110007").state("Madhya Pradesh").city("Jaipur")
                        .board(cbseBoard).stream(scienceStream).build()
        );

        for (DataCenterRecord candidate : incompleteCases) {
            candidate.setCurrentAssignedUser(validatorUser);
            persistRecord(candidate);
            BadRequestException ex = assertThrows(BadRequestException.class, () ->
                    recordService.applyValidationOutcome(candidate.getId(), DataCenterValidationDecisionRequest.builder()
                            .outcome(DataCenterValidationStatus.VALIDATED)
                            .build()));
            assertNotNull(ex.getMessage());
            assertEquals(DataCenterStage.VALIDATION, candidate.getCurrentStage(),
                    "Incomplete record " + candidate.getRecordCode() + " must stay in VALIDATION");
            assertEquals(DataCenterValidationStatus.PENDING, candidate.getValidationStatus());
            assertNull(candidate.getValidatedAt());
            assertTrue(stageHistories.stream().noneMatch(h -> candidate.getId().equals(h.getRecord().getId())));
        }

        // 8. Complete valid record succeeds cleanly (including optional School)
        DataCenterRecord validRec = persistRecord(DataCenterRecord.builder()
                .recordCode("DC-OK1").currentStage(DataCenterStage.COLLECTED)
                .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                .currentAssignedUser(validatorUser)
                .fullName("Valid Student").studentPhone("9111110099").normalizedPhone("9111110099")
                .state("Madhya Pradesh").city("Indore").board(cbseBoard).stream(scienceStream)
                .school("Delhi Public School").build());

        DataCenterRecordResponse okResp = recordService.applyValidationOutcome(
                validRec.getId(),
                DataCenterValidationDecisionRequest.builder()
                        .outcome(DataCenterValidationStatus.VALIDATED)
                        .validationRemarks("All fields complete")
                        .build());
        assertEquals(DataCenterStage.COMMUNITY, okResp.getCurrentStage());
        assertEquals(DataCenterValidationStatus.VALIDATED, okResp.getValidationStatus());
        assertEquals("Delhi Public School", okResp.getSchool());
    }

    @Test
    @DisplayName("Strict Record-Level Isolation: Validation and Community users access ONLY records assigned to them")
    void testStrictUserIsolationForValidationAndCommunityUsers() throws Exception {
        authenticateAsCollector(collectorUser);
        DataCenterRecordResponse r1Resp = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9555500001").sourceId(metaSource.getId()).build());
        DataCenterRecord recAssignedV1 = recordStore.get(r1Resp.getId());
        recAssignedV1.setCurrentAssignedUser(validatorUser);

        DataCenterRecord unassignedVal = persistRecord(DataCenterRecord.builder()
                .recordCode("DC-ISO-U").currentStage(DataCenterStage.VALIDATION)
                .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                .studentPhone("9555500002").normalizedPhone("9555500002").currentAssignedUser(null).build());

        DataCenterRecord assignedToV2 = persistRecord(DataCenterRecord.builder()
                .recordCode("DC-ISO-V2").currentStage(DataCenterStage.VALIDATION)
                .validationStatus(DataCenterValidationStatus.PENDING).communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                .studentPhone("9555500003").normalizedPhone("9555500003").currentAssignedUser(validatorUser2).build());

        DataCenterRecord assignedToC2 = persistRecord(DataCenterRecord.builder()
                .recordCode("DC-ISO-C2").currentStage(DataCenterStage.COMMUNITY)
                .validationStatus(DataCenterValidationStatus.VALIDATED).communityStatus(DataCenterCommunityStatus.PENDING)
                .studentPhone("9555500004").normalizedPhone("9555500004").currentAssignedUser(communityUser2).build());

        // Validator1 CAN view r1 (assigned to validator1)
        authenticateAsValidator();
        assertDoesNotThrow(() -> recordService.getRecordById(recAssignedV1.getId()));
        // Validator1 CANNOT view unassigned or validator2's or community's records
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(unassignedVal.getId()));
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(assignedToV2.getId()));
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(assignedToC2.getId()));

        // Community1 CANNOT view unassigned, validation, collected, or community2's records
        authenticateAsCommunity();
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(recAssignedV1.getId()));
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(assignedToV2.getId()));
        assertThrows(UnauthorizedException.class, () -> recordService.getRecordById(assignedToC2.getId()));

        // Admin VIEW_ALL CAN view all records across every stage
        authenticateAsAdmin();
        assertDoesNotThrow(() -> recordService.getRecordById(recAssignedV1.getId()));
        assertDoesNotThrow(() -> recordService.getRecordById(unassignedVal.getId()));
        assertDoesNotThrow(() -> recordService.getRecordById(assignedToC2.getId()));
    }

    @Test
    @DisplayName("Round-Robin Distribution + Max Workload + Auto-Permissions + Logs across Validation & Community stages")
    void testRoundRobinWorkloadAutoPermissionsAndLogs() throws Exception {
        authenticateAsAdmin();

        // 1. Configure VALIDATION round-robin with validatorUser & validatorUser2, maxActiveAssignments = 2
        DataCenterDistributionConfigResponse valCfg = distributionService.updateDistributionConfig(
                DataCenterStage.VALIDATION,
                DataCenterDistributionConfigRequest.builder()
                        .enabled(true)
                        .maxActiveAssignments(2)
                        .participants(List.of(
                                DataCenterDistributionConfigRequest.ParticipantItem.builder()
                                        .userId(validatorUser.getId()).sortOrder(0).active(true).build(),
                                DataCenterDistributionConfigRequest.ParticipantItem.builder()
                                        .userId(validatorUser2.getId()).sortOrder(1).active(true).build()
                        ))
                        .build());

        assertTrue(valCfg.isEnabled());
        assertEquals(2, valCfg.getParticipants().size());
        // Automatic stage permission assignment must grant Validation perms without VIEW_ALL or LEAD_*
        Set<String> v1Perms = accessService.getEffectivePermissionsForUser(validatorUser);
        Set<String> v2Perms = accessService.getEffectivePermissionsForUser(validatorUser2);
        assertTrue(v1Perms.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name()));
        assertTrue(v2Perms.contains(PermissionType.DATA_CENTER_MARK_VALIDATED.name()));
        assertFalse(v1Perms.contains(PermissionType.DATA_CENTER_VIEW_ALL.name()));
        assertFalse(v1Perms.contains(PermissionType.LEAD_READ.name()));

        // 2. Configure COMMUNITY round-robin independently with communityUser & communityUser2, maxActiveAssignments = 1
        distributionService.updateDistributionConfig(
                DataCenterStage.COMMUNITY,
                DataCenterDistributionConfigRequest.builder()
                        .enabled(true)
                        .maxActiveAssignments(1)
                        .participants(List.of(
                                DataCenterDistributionConfigRequest.ParticipantItem.builder()
                                        .userId(communityUser.getId()).sortOrder(0).active(true).build(),
                                DataCenterDistributionConfigRequest.ParticipantItem.builder()
                                        .userId(communityUser2.getId()).sortOrder(1).active(true).build()
                        ))
                        .build());

        Set<String> c1Perms = accessService.getEffectivePermissionsForUser(communityUser);
        assertTrue(c1Perms.contains(PermissionType.DATA_CENTER_VIEW_COMMUNITY.name()));
        assertFalse(c1Perms.contains(PermissionType.DATA_CENTER_VIEW_ALL.name()));

        // 3. Collector creates 5 records -> V1 (1/2), V2 (1/2), V1 (2/2), V2 (2/2), 5th unassigned (both at max 2/2)
        authenticateAsCollector(collectorUser);
        List<DataCenterRecordResponse> createdList = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            createdList.add(recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                    .studentPhone("944440000" + i)
                    .sourceId(metaSource.getId())
                    .build()));
        }

        assertEquals(validatorUser.getId(), recordStore.get(createdList.get(0).getId()).getCurrentAssignedUser().getId());
        assertEquals(validatorUser2.getId(), recordStore.get(createdList.get(1).getId()).getCurrentAssignedUser().getId());
        assertEquals(validatorUser.getId(), recordStore.get(createdList.get(2).getId()).getCurrentAssignedUser().getId());
        assertEquals(validatorUser2.getId(), recordStore.get(createdList.get(3).getId()).getCurrentAssignedUser().getId());
        assertNull(recordStore.get(createdList.get(4).getId()).getCurrentAssignedUser(),
                "5th record must stay unassigned when all participants reach max workload 2");

        // Verify distribution logs recorded 4 ASSIGNED and 1 UNASSIGNED with skip reasons
        authenticateAsAdmin();
        PageResponseDTO<DataCenterDistributionLogResponse> valLogs =
                distributionService.getDistributionLogs(DataCenterStage.VALIDATION, null, 0, 20);
        assertEquals(5, valLogs.getTotalElements());
        assertEquals(4, valLogs.getContent().stream().filter(l -> "ASSIGNED".equals(l.getResult())).count());
        assertTrue(valLogs.getContent().stream().anyMatch(l ->
                "UNASSIGNED".equals(l.getResult()) && l.getSkippedUsersJson().contains("MAX_WORKLOAD_REACHED")));

        // 4. Validator1 validates record 1 -> frees V1 validation workload & distributes to Community1!
        authenticateAs(validatorUser, v1Perms.toArray(new String[0]));
        recordService.applyValidationOutcome(
                createdList.get(0).getId(),
                DataCenterValidationDecisionRequest.builder()
                        .outcome(DataCenterValidationStatus.VALIDATED)
                        .updates(DataCenterRecordRequest.builder()
                                .fullName("Student 1").studentPhone("9444400001")
                                .state("Madhya Pradesh").city("Indore")
                                .boardId(cbseBoard.getId()).streamId(scienceStream.getId())
                                .school("St Paul School").build())
                        .build());
        DataCenterRecord stored1 = recordStore.get(createdList.get(0).getId());
        assertEquals(communityUser.getId(), stored1.getCurrentAssignedUser().getId());
        assertEquals("St Paul School", stored1.getSchool());
        assertEquals(1, recordRepository.countActiveValidationWorkloadByUserId(validatorUser.getId()));

        // Validator2 validates record 2 -> distributes to Community2!
        authenticateAs(validatorUser2, v2Perms.toArray(new String[0]));
        recordService.applyValidationOutcome(
                createdList.get(1).getId(),
                DataCenterValidationDecisionRequest.builder()
                        .outcome(DataCenterValidationStatus.VALIDATED)
                        .updates(DataCenterRecordRequest.builder()
                                .fullName("Student 2").studentPhone("9444400002")
                                .state("Madhya Pradesh").city("Indore")
                                .boardId(cbseBoard.getId()).streamId(scienceStream.getId()).build())
                        .build());
        assertEquals(communityUser2.getId(), recordStore.get(createdList.get(1).getId()).getCurrentAssignedUser().getId());

        // 5. Removing validatorUser2 from VALIDATION safely revokes unused Validation auto-permissions
        authenticateAsAdmin();
        DataCenterStageUsersSummaryResponse afterRemove = distributionService.updateStageUsers(
                DataCenterStage.VALIDATION, List.of(validatorUser.getId()));
        assertEquals(1, afterRemove.getAssignedUsers().size());
        Set<String> v2PermsAfterRemove = accessService.getEffectivePermissionsForUser(validatorUser2);
        assertFalse(v2PermsAfterRemove.contains(PermissionType.DATA_CENTER_VIEW_VALIDATION_QUEUE.name()),
                "Unused auto-granted stage permission must be revoked upon participant removal");
    }
}
