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
    private DataCenterRecordServiceImpl recordService;
    private DataCenterBulkUploadServiceImpl bulkUploadService;
    private DataCenterTransferServiceImpl transferService;
    private LocationServiceImpl locationService;
    private LeadDeduplicationServiceImpl deduplicationService;

    private User collectorUser;
    private User collectorUser2;
    private User validatorUser;
    private User communityUser;
    private User adminUser;
    private Grade grade12;
    private Board cbseBoard;
    private Stream scienceStream;
    private CourseType ugType;
    private Course btechCourse;
    private Program soetProgram;
    private LeadSource metaSource;

    private Map<UUID, DataCenterRecord> recordStore;
    private List<DataCenterStageHistory> stageHistories;
    private List<DataCenterAuditHistory> auditHistories;
    private List<DataCenterTransferHistory> transferHistories;
    private List<DataCenterUserPermission> userOverrides;
    private Map<UUID, DataCenterImportBatch> batchStore;

    @BeforeEach
    void setUp() {
        recordStore = new LinkedHashMap<>();
        stageHistories = new ArrayList<>();
        auditHistories = new ArrayList<>();
        transferHistories = new ArrayList<>();
        userOverrides = new ArrayList<>();
        batchStore = new LinkedHashMap<>();

        locationService = new LocationServiceImpl();
        deduplicationService = new LeadDeduplicationServiceImpl(leadRepository, leadStatusHistoryRepository);
        fieldSecurityService = new DataCenterFieldSecurityService(stageFieldConfigRepository);
        accessService = new DataCenterAccessService(userRepository, stageFieldConfigRepository, userPermissionRepository);
        accessService.setFieldSecurityService(fieldSecurityService);

        recordService = new DataCenterRecordServiceImpl(
                recordRepository, stageHistoryRepository, auditHistoryRepository, assignmentRepository,
                stageFieldConfigRepository, accessService, fieldSecurityService, deduplicationService,
                locationService, gradeRepository, boardRepository, streamRepository,
                courseTypeRepository, courseRepository, programRepository, userRepository);

        bulkUploadService = new DataCenterBulkUploadServiceImpl(
                recordRepository, batchRepository, accessService, recordService, deduplicationService,
                locationService, gradeRepository, boardRepository, streamRepository,
                courseTypeRepository, courseRepository, programRepository);

        transferService = new DataCenterTransferServiceImpl(
                recordRepository, transferHistoryRepository, leadSourceRepository, accessService, recordService, leadService);

        collectorUser = User.builder().username("collector1").firstName("Col").lastName("One").email("c1@ru.in").active(true).build();
        collectorUser.setId(UUID.randomUUID());
        collectorUser2 = User.builder().username("collector2").firstName("Col").lastName("Two").email("c2@ru.in").active(true).build();
        collectorUser2.setId(UUID.randomUUID());
        validatorUser = User.builder().username("validator1").firstName("Val").lastName("One").email("v1@ru.in").active(true).build();
        validatorUser.setId(UUID.randomUUID());
        communityUser = User.builder().username("community1").firstName("Com").lastName("One").email("m1@ru.in").active(true).build();
        communityUser.setId(UUID.randomUUID());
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

        for (User u : List.of(collectorUser, collectorUser2, validatorUser, communityUser, adminUser)) {
            when(userRepository.findByUsername(u.getUsername())).thenReturn(Optional.of(u));
            when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        }
        when(userRepository.findAllNonDeletedWithRoles())
                .thenReturn(List.of(collectorUser, collectorUser2, validatorUser, communityUser, adminUser));
        when(userRepository.findAllById(anyCollection())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            Collection<UUID> ids = inv.getArgument(0);
            return List.of(collectorUser, collectorUser2, validatorUser, communityUser, adminUser).stream()
                    .filter(u -> ids.contains(u.getId()))
                    .toList();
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

        // Phone-only record accepted cleanly with no name/city/state/academic fields
        DataCenterRecordResponse phoneOnly = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876543210")
                .collectionSource("Campus Fair")
                .build());
        assertEquals(DataCenterStage.COLLECTED, phoneOnly.getCurrentStage());
        assertEquals("9876543210", phoneOnly.getNormalizedPhone());
        assertNull(phoneOnly.getFullName());

        // Missing phone rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().fullName("No Phone").build()));

        // Invalid phone rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("12345").build()));

        // Duplicate normalized phone (+91 prefix) rejected
        assertThrows(BadRequestException.class, () -> recordService.createCollectedRecord(
                DataCenterRecordRequest.builder().studentPhone("+91 98765-43210").build()));

        // No Leads created during Data Center Collection
        verify(leadService, never()).create(any());
        verify(leadRepository, never()).save(any());
    }

    @Test
    @DisplayName("Collection Bulk Upload: supports phone-only and partial Excel, flags duplicates/errors, creates COLLECTED only")
    void testBulkUploadPreviewExecuteAndErrorReport() throws Exception {
        authenticateAsCollector(collectorUser);

        // Existing record to trigger DB duplicate check
        recordService.createCollectedRecord(DataCenterRecordRequest.builder().studentPhone("9999900000").build());

        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row h = sheet.createRow(0);
            h.createCell(0).setCellValue("Student Phone Number");
            h.createCell(1).setCellValue("Student Name");
            h.createCell(2).setCellValue("City");
            h.createCell(3).setCellValue("State");

            // Row 2: Phone-only valid
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("9811111111");

            // Row 3: Partial valid with valid State/City
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("+91 9822222222");
            r2.createCell(1).setCellValue("Rahul Sharma");
            r2.createCell(2).setCellValue("Indore");
            r2.createCell(3).setCellValue("Madhya Pradesh");

            // Row 4: Duplicate existing normalized phone
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("09999900000");

            // Row 5: Invalid City/State mismatch
            Row r4 = sheet.createRow(4);
            r4.createCell(0).setCellValue("9833333333");
            r4.createCell(2).setCellValue("Mumbai");
            r4.createCell(3).setCellValue("Madhya Pradesh");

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

        DataCenterBulkImportResponse executed = bulkUploadService.executeBulkUpload(file, "School Drive", "Camp-A", null);
        assertNotNull(executed.getBatchId());
        assertEquals(2, executed.getAcceptedRows());
        assertEquals(1, executed.getDuplicateRows());
        assertEquals(1, executed.getFailedRows());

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
        DataCenterRecordResponse recResp = recordService.createCollectedRecord(DataCenterRecordRequest.builder()
                .studentPhone("9876500001")
                .build());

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
        DataCenterRecordResponse rec2 = recordService.createCollectedRecord(DataCenterRecordRequest.builder().studentPhone("9876500002").build());
        DataCenterRecordResponse rec3 = recordService.createCollectedRecord(DataCenterRecordRequest.builder().studentPhone("9876500003").build());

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
                .collectionSource("Seminar")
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

        // Move record to COMMUNITY stage via validator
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
                .build());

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
        // Initially zero grants on users
        List<DataCenterUserAccessSummaryRow> initialSummary = accessService.getAllUsersPermissionSummary();
        assertEquals(5, initialSummary.size());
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
}
