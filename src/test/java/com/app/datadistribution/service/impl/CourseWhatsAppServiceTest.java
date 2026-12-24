package com.app.datadistribution.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.config.PermissionMetadataRegistry;
import com.app.datadistribution.dto.whatsapp.CoursePosterDTO;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareRequest;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareResponse;
import com.app.datadistribution.dto.whatsapp.PreparedCourseWhatsAppMessageDTO;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptLogResponse;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptRecordRequest;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseCommunicationConfig;
import com.app.datadistribution.entity.CourseImage;
import com.app.datadistribution.entity.CourseInfoPanel;
import com.app.datadistribution.entity.CourseWhatsAppMessage;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadStatus;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.StudentWhatsAppMessageLog;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.enums.RegistrationStatus;
import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.repository.CourseCommunicationConfigRepository;
import com.app.datadistribution.repository.CourseImageRepository;
import com.app.datadistribution.repository.CourseInfoPanelRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseWhatsAppMessageRepository;
import com.app.datadistribution.repository.LeadRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.repository.StudentWhatsAppMessageLogRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.FileStorageService;
import com.app.datadistribution.service.interfaces.ICrmConfigService;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;

@ExtendWith(MockitoExtension.class)
class CourseWhatsAppServiceTest {

    @Mock
    private CourseWhatsAppMessageRepository messageRepository;
    @Mock
    private StudentWhatsAppMessageLogRepository logRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private ProgramRepository programRepository;
    @Mock
    private CourseInfoPanelRepository infoPanelRepository;
    @Mock
    private CourseCommunicationConfigRepository configRepository;
    @Mock
    private CourseImageRepository courseImageRepository;
    @Mock
    private FileStorageService fileStorageService;
    @Mock
    private LeadRepository leadRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ICrmConfigService crmConfigService;
    @Mock
    private ILeadDataScopeService leadDataScopeService;

    @InjectMocks
    private CourseWhatsAppServiceImpl whatsAppService;

    private Lead lead;
    private User counselorUser;
    private User hodAssignedCounselor;
    private Program ugProgram;
    private Course bbaCourse;
    private Course bcaCourse;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("counselor_initiator", "N/A"));

        counselorUser = User.builder().username("counselor_initiator").firstName("Initiator").lastName("User").build();
        counselorUser.setId(UUID.randomUUID());

        hodAssignedCounselor = User.builder().username("hod_rahul").firstName("Rahul").lastName("Verma (HOD)").build();
        hodAssignedCounselor.setId(UUID.randomUUID());

        ugProgram = Program.builder().name("Undergraduate Admissions").code("UG").build();
        ugProgram.setId(UUID.randomUUID());

        bbaCourse = Course.builder()
                .courseName("BBA Core")
                .courseCode("BBA-01")
                .duration(3)
                .durationUnit("Years")
                .fees(85000.0)
                .programs(new HashSet<>(Set.of(ugProgram)))
                .build();
        bbaCourse.setId(UUID.randomUUID());

        bcaCourse = Course.builder()
                .courseName("BCA AI & ML")
                .courseCode("BCA-02")
                .duration(3)
                .durationUnit("Years")
                .fees(70000.0)
                .programs(new HashSet<>(Set.of(ugProgram)))
                .build();
        bcaCourse.setId(UUID.randomUUID());

        lead = Lead.builder()
                .leadCode("LEAD-101")
                .fullName("Ananya Singh")
                .phoneNumber("9876543210")
                .assignedTo(hodAssignedCounselor)
                .registrationStatus(RegistrationStatus.NONE)
                .currentStatus(LeadStatus.builder().code("INTERESTED").name("Interested").build())
                .build();
        lead.setId(UUID.randomUUID());

        lenient().when(userRepository.findByUsername("counselor_initiator")).thenReturn(Optional.of(counselorUser));
        lenient().when(logRepository.save(any(StudentWhatsAppMessageLog.class))).thenAnswer(inv -> {
            StudentWhatsAppMessageLog l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            return l;
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void prepareMultiCourseMessages_ShouldRenderPersonalVariablesFromLeadAndCoursesAndRoleAgnosticCounselor() throws Exception {
        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(List.of(bbaCourse.getId(), bcaCourse.getId())))
                .thenReturn(List.of(bbaCourse, bcaCourse));
        when(infoPanelRepository.findByCourseIdAndAcademicSessionAndIsDeletedFalse(eq(bbaCourse.getId()), any()))
                .thenReturn(Optional.of(CourseInfoPanel.builder()
                        .course(bbaCourse)
                        .academicSession("2026-27")
                        .courseFee("₹ 90,000 / year")
                        .duration("3 Years Full-Time")
                        .build()));
        when(infoPanelRepository.findByCourseIdAndAcademicSessionAndIsDeletedFalse(eq(bcaCourse.getId()), any()))
                .thenReturn(Optional.empty());
        when(infoPanelRepository.findFirstByCourseIdAndIsDeletedFalseOrderByCreatedAtDesc(bcaCourse.getId()))
                .thenReturn(Optional.empty());
        when(crmConfigService.getRegistrationFormUrl()).thenReturn(Optional.of("https://portal.ru.edu/apply"));

        CourseWhatsAppMessage bbaMsg = CourseWhatsAppMessage.builder()
                .course(bbaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .messageBody("Hello {{studentName}}, Course: {{courseName}}, Program: {{programName}}, Fee: {{courseFees}}, Duration: {{courseDuration}}, Counselor: {{academicCounselorName}}")
                .enabled(true)
                .build();
        bbaMsg.setId(UUID.randomUUID());

        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                List.of(bbaCourse.getId(), bcaCourse.getId()),
                WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(List.of(bbaMsg));

        MultiCourseWhatsAppPrepareRequest req = MultiCourseWhatsAppPrepareRequest.builder()
                .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId()))
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .build();

        MultiCourseWhatsAppPrepareResponse res = whatsAppService.prepareMultiCourseMessages(lead.getId(), req);

        assertEquals(2, res.getItems().size());

        PreparedCourseWhatsAppMessageDTO bbaItem = res.getItems().get(0);
        assertTrue(bbaItem.isValid());
        assertTrue(bbaItem.getRenderedMessage().contains("Ananya Singh"));
        assertTrue(bbaItem.getRenderedMessage().contains("BBA Core"));
        assertTrue(bbaItem.getRenderedMessage().contains("Undergraduate Admissions"));
        assertTrue(bbaItem.getRenderedMessage().contains("₹ 90,000 / year"));
        assertTrue(bbaItem.getRenderedMessage().contains("3 Years Full-Time"));
        assertTrue(bbaItem.getRenderedMessage().contains("Rahul Verma (HOD)"));
        assertTrue(bbaItem.getWhatsAppUrl().startsWith("https://web.whatsapp.com/send?phone=919876543210&text="));
        assertTrue(bbaItem.getWhatsAppMobileUrl().startsWith("https://wa.me/919876543210?text="));
        assertTrue(bbaItem.getWhatsAppAppUrl().startsWith("whatsapp://send?phone=919876543210&text="));
        assertFalse(bbaItem.getWhatsAppUrl().contains("+"));
        assertFalse(bbaItem.isHasPoster());
        assertNotNull(bbaItem.getPosterWarning());

        // Second course has no configured template -> reported cleanly without breaking first course
        PreparedCourseWhatsAppMessageDTO bcaItem = res.getItems().get(1);
        assertFalse(bcaItem.isValid());
        assertNull(bcaItem.getWhatsAppUrl());
        assertTrue(bcaItem.getValidationError().contains("BCA AI & ML"));
    }

    @Test
    void prepareMultiCourseMessages_ShouldIsolatePostersPerCourseAndPreserveTemplateUrl() throws Exception {
        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(List.of(bbaCourse.getId(), bcaCourse.getId())))
                .thenReturn(List.of(bbaCourse, bcaCourse));
        when(crmConfigService.getRegistrationFormUrl()).thenReturn(Optional.of("https://portal.ru.edu/apply"));

        CourseImage bbaPoster = CourseImage.builder()
                .course(bbaCourse)
                .imageUrl("/uploads/courses/bba/poster.png")
                .displayName("BBA Poster")
                .active(true)
                .build();
        bbaPoster.setId(UUID.randomUUID());

        CourseImage bcaPoster = CourseImage.builder()
                .course(bcaCourse)
                .imageUrl("/uploads/courses/bca/poster.png")
                .displayName("BCA Poster")
                .active(true)
                .build();
        bcaPoster.setId(UUID.randomUUID());

        when(configRepository.findByCourseIdAndIsDeletedFalse(bbaCourse.getId()))
                .thenReturn(Optional.of(CourseCommunicationConfig.builder().course(bbaCourse).whatsappImage(bbaPoster).build()));
        when(configRepository.findByCourseIdAndIsDeletedFalse(bcaCourse.getId()))
                .thenReturn(Optional.of(CourseCommunicationConfig.builder().course(bcaCourse).whatsappImage(bcaPoster).build()));
        when(fileStorageService.exists("/uploads/courses/bba/poster.png")).thenReturn(true);
        when(fileStorageService.exists("/uploads/courses/bca/poster.png")).thenReturn(true);

        CourseWhatsAppMessage bbaMsg = CourseWhatsAppMessage.builder()
                .course(bbaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .messageBody("Hello {{studentName}}, explore {{courseName}}: https://renaissance.ac.in/bba")
                .enabled(true)
                .build();
        bbaMsg.setId(UUID.randomUUID());

        CourseWhatsAppMessage bcaMsg = CourseWhatsAppMessage.builder()
                .course(bcaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .messageBody("Hello {{studentName}}, explore {{courseName}}.")
                .enabled(true)
                .build();
        bcaMsg.setId(UUID.randomUUID());

        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                List.of(bbaCourse.getId(), bcaCourse.getId()),
                WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(List.of(bbaMsg, bcaMsg));

        MultiCourseWhatsAppPrepareResponse res = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId()))
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .build());

        assertEquals(2, res.getItems().size());
        PreparedCourseWhatsAppMessageDTO itemA = res.getItems().get(0);
        PreparedCourseWhatsAppMessageDTO itemB = res.getItems().get(1);

        assertTrue(itemA.isHasPoster());
        assertEquals(bbaPoster.getId(), itemA.getPosterImageId());
        assertTrue(itemA.getRenderedMessage().contains("https://renaissance.ac.in/bba"));
        assertTrue(itemA.getPosterFileEndpoint().contains(bbaCourse.getId().toString()));

        assertTrue(itemB.isHasPoster());
        assertEquals(bcaPoster.getId(), itemB.getPosterImageId());
        assertNotEquals(itemA.getPosterImageId(), itemB.getPosterImageId());
        assertTrue(itemB.getPosterFileEndpoint().contains(bcaCourse.getId().toString()));
    }

    @Test
    void uploadReplaceAndRemovePoster_ShouldManageConfigAndCleanOldPoster() throws Exception {
        when(courseRepository.findById(bbaCourse.getId())).thenReturn(Optional.of(bbaCourse));
        CourseImage oldPoster = CourseImage.builder()
                .course(bbaCourse)
                .imageUrl("/uploads/courses/bba/old.png")
                .displayName("Old Poster")
                .active(true)
                .build();
        oldPoster.setId(UUID.randomUUID());

        CourseCommunicationConfig config = CourseCommunicationConfig.builder()
                .course(bbaCourse)
                .whatsappImage(oldPoster)
                .build();
        when(configRepository.findByCourseIdAndIsDeletedFalse(bbaCourse.getId())).thenReturn(Optional.of(config));
        when(configRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(courseImageRepository.save(any())).thenAnswer(inv -> {
            CourseImage img = inv.getArgument(0);
            if (img.getId() == null) img.setId(UUID.randomUUID());
            return img;
        });

        MockMultipartFile file = new MockMultipartFile("file", "new.png", "image/png", new byte[]{1, 2, 3});
        when(fileStorageService.storeFile(eq(file), any())).thenReturn("/uploads/courses/bba/new.png");
        when(fileStorageService.exists("/uploads/courses/bba/new.png")).thenReturn(true);
        lenient().when(fileStorageService.detectMediaType("/uploads/courses/bba/new.png")).thenReturn("image/png");

        CoursePosterDTO uploaded = whatsAppService.uploadOrReplaceCoursePoster(bbaCourse.getId(), file, "MBA Poster 2027");
        assertTrue(uploaded.isHasPoster());
        assertEquals("MBA Poster 2027", uploaded.getDisplayName());
        assertTrue(oldPoster.isDeleted());
        verify(fileStorageService).deleteFile("/uploads/courses/bba/old.png");

        whatsAppService.removeCoursePoster(bbaCourse.getId());
        assertNull(config.getWhatsappImage());
        verify(fileStorageService).deleteFile("/uploads/courses/bba/new.png");
    }

    @Test
    void prepareMultiCourseMessages_ShouldRejectWhenCounselorMissingOrRegistrationLinkUnconfigured() throws Exception {
        lead.setAssignedTo(null);
        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(List.of(bbaCourse.getId()))).thenReturn(List.of(bbaCourse));
        when(crmConfigService.getRegistrationFormUrl()).thenReturn(Optional.empty());

        CourseWhatsAppMessage regMsg = CourseWhatsAppMessage.builder()
                .course(bbaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.REGISTRATION_FORM_MESSAGE)
                .messageBody("Hi {{studentName}}, apply at {{registrationFormLink}} or contact {{academicCounselorName}}.")
                .enabled(true)
                .build();
        regMsg.setId(UUID.randomUUID());

        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                List.of(bbaCourse.getId()),
                WhatsAppMessageType.REGISTRATION_FORM_MESSAGE))
                .thenReturn(List.of(regMsg));

        MultiCourseWhatsAppPrepareResponse res = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId()))
                        .messageType(WhatsAppMessageType.REGISTRATION_FORM_MESSAGE)
                        .build());

        PreparedCourseWhatsAppMessageDTO item = res.getItems().get(0);
        assertFalse(item.isValid());
        assertTrue(item.getValidationError().contains("Registration form link is not configured"));
        assertTrue(item.getValidationError().contains("No Academic Counselor"));
        assertNull(item.getWhatsAppUrl());
    }

    @Test
    void alternateNumberFlow_ShouldUseAlternateNumberAndLeaveOriginalLeadPhoneUntouched() throws Exception {
        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(List.of(bbaCourse.getId()))).thenReturn(List.of(bbaCourse));
        when(crmConfigService.getRegistrationFormUrl()).thenReturn(Optional.of("https://portal.ru.edu/apply"));

        CourseWhatsAppMessage msg = CourseWhatsAppMessage.builder()
                .course(bbaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.INITIAL_FOLLOWUP)
                .messageBody("Hi {{studentName}}, following up on {{courseName}}.")
                .enabled(true)
                .build();
        msg.setId(UUID.randomUUID());
        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                List.of(bbaCourse.getId()),
                WhatsAppMessageType.INITIAL_FOLLOWUP))
                .thenReturn(List.of(msg));

        MultiCourseWhatsAppPrepareResponse prepared = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId()))
                        .messageType(WhatsAppMessageType.INITIAL_FOLLOWUP)
                        .useAlternateNumber(true)
                        .alternateCountryCode("91")
                        .alternatePhoneNumber("9123456789")
                        .build());

        PreparedCourseWhatsAppMessageDTO item = prepared.getItems().get(0);
        assertTrue(item.isValid());
        assertTrue(item.isAlternateNumberUsed());
        assertTrue(item.getWhatsAppUrl().startsWith("https://web.whatsapp.com/send?phone=919123456789&text="));
        assertTrue(item.getWhatsAppMobileUrl().startsWith("https://wa.me/919123456789?text="));
        assertTrue(item.getWhatsAppAppUrl().startsWith("whatsapp://send?phone=919123456789&text="));
        assertEquals("********6789", item.getRecipientPhoneMasked());

        // Original lead contact number must remain untouched
        assertEquals("9876543210", lead.getPhoneNumber());
        assertNull(lead.getAlternatePhoneNumber());

        WhatsAppAttemptLogResponse attempt = whatsAppService.recordAttempt(
                lead.getId(),
                WhatsAppAttemptRecordRequest.builder()
                        .courseId(bbaCourse.getId())
                        .templateId(msg.getId())
                        .messageType(WhatsAppMessageType.INITIAL_FOLLOWUP)
                        .actionStatus(WhatsAppAttemptStatus.ALTERNATE_NUMBER_USED)
                        .alternateNumberUsed(true)
                        .alternateCountryCode("91")
                        .alternatePhoneNumber("9123456789")
                        .build());

        assertTrue(attempt.isWhatsAppOpened());
        assertTrue(attempt.isAlternateNumberUsed());
        assertEquals(WhatsAppAttemptStatus.ALTERNATE_NUMBER_USED, attempt.getResultStatus());
    }

    @Test
    void registeredLeadWarning_ShouldSurfaceWhenRegistrationFormSelected() throws Exception {
        lead.setRegistrationStatus(RegistrationStatus.COMPLETED_MATCHED);
        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(List.of(bbaCourse.getId()))).thenReturn(List.of(bbaCourse));
        when(crmConfigService.getRegistrationFormUrl()).thenReturn(Optional.of("https://portal.ru.edu/apply"));
        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                List.of(bbaCourse.getId()),
                WhatsAppMessageType.REGISTRATION_FORM_MESSAGE))
                .thenReturn(List.of());

        MultiCourseWhatsAppPrepareResponse res = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId()))
                        .messageType(WhatsAppMessageType.REGISTRATION_FORM_MESSAGE)
                        .build());

        assertTrue(res.isRegisteredStudent());
        assertNotNull(res.getJourneyWarning());
        assertTrue(res.getJourneyWarning().contains("already marked registered"));
    }

    @Test
    void allNewWhatsAppPermissionsShouldBeRegisteredInMetadataRegistry() {
        List<PermissionType> required = List.of(
                PermissionType.COURSE_WHATSAPP_MESSAGE_VIEW,
                PermissionType.COURSE_WHATSAPP_MESSAGE_CREATE,
                PermissionType.COURSE_WHATSAPP_MESSAGE_UPDATE,
                PermissionType.COURSE_WHATSAPP_MESSAGE_DELETE,
                PermissionType.COURSE_WHATSAPP_MESSAGE_BULK_IMPORT,
                PermissionType.WHATSAPP_TEMPLATE_GLOBAL_MANAGE,
                PermissionType.COURSE_POSTER_VIEW,
                PermissionType.COURSE_POSTER_UPLOAD,
                PermissionType.COURSE_POSTER_UPDATE,
                PermissionType.COURSE_POSTER_DELETE,
                PermissionType.STUDENT_WHATSAPP_MESSAGE_PREPARE,
                PermissionType.STUDENT_WHATSAPP_MESSAGE_SEND_ACTION,
                PermissionType.STUDENT_WHATSAPP_MESSAGE_HISTORY_VIEW);

        for (PermissionType perm : required) {
            assertNotNull(PermissionMetadataRegistry.getMetadata(perm),
                    "Missing permission metadata for " + perm);
        }
    }

    @Test
    void multiPosterLifecycle_UploadFiveToggleDisableReplaceDeleteAndFilterActiveOnly() throws Exception {
        when(courseRepository.findById(bbaCourse.getId())).thenReturn(Optional.of(bbaCourse));
        List<CourseImage> storedImages = new java.util.ArrayList<>();
        when(courseImageRepository.findByCourseIdAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(bbaCourse.getId()))
                .thenAnswer(inv -> storedImages.stream().filter(i -> !i.isDeleted()).toList());
        when(courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(bbaCourse.getId()))
                .thenAnswer(inv -> storedImages.stream().filter(i -> !i.isDeleted() && i.isActive()).toList());
        when(courseImageRepository.save(any(CourseImage.class))).thenAnswer(inv -> {
            CourseImage img = inv.getArgument(0);
            if (img.getId() == null) {
                img.setId(UUID.randomUUID());
                storedImages.add(img);
            }
            return img;
        });
        when(courseImageRepository.findByIdAndCourseIdAndIsDeletedFalse(any(UUID.class), eq(bbaCourse.getId())))
                .thenAnswer(inv -> {
                    UUID pid = inv.getArgument(0);
                    return storedImages.stream().filter(i -> !i.isDeleted() && i.getId().equals(pid)).findFirst();
                });

        List<org.springframework.web.multipart.MultipartFile> files = List.of(
                new MockMultipartFile("files", "admission.png", "image/png", new byte[]{1, 2, 3}),
                new MockMultipartFile("files", "specialization.png", "image/png", new byte[]{1, 2, 4}),
                new MockMultipartFile("files", "scholarship.png", "image/png", new byte[]{1, 2, 5}),
                new MockMultipartFile("files", "career.png", "image/png", new byte[]{1, 2, 6}),
                new MockMultipartFile("files", "campus.png", "image/png", new byte[]{1, 2, 7})
        );
        when(fileStorageService.storeFile(any(), any())).thenAnswer(inv -> {
            MockMultipartFile f = inv.getArgument(0);
            return "/uploads/courses/bba/" + f.getOriginalFilename();
        });
        when(fileStorageService.exists(any())).thenReturn(true);

        List<CoursePosterDTO> created = whatsAppService.uploadCoursePosters(
                bbaCourse.getId(),
                files,
                List.of("Admission Poster", "Specialization Poster", "Scholarship Poster", "Career Poster", "Campus Poster"),
                "MBA Admission Pack",
                "Admission");

        assertEquals(5, created.size());
        assertEquals("Admission Poster", created.get(0).getDisplayName());
        assertEquals("Campus Poster", created.get(4).getDisplayName());
        assertEquals(5, whatsAppService.getCoursePosters(bbaCourse.getId(), true).size());

        // Disable Scholarship Poster -> excluded from activeOnly=true
        UUID scholarshipId = created.get(2).getId();
        CoursePosterDTO disabled = whatsAppService.toggleCoursePosterActive(bbaCourse.getId(), scholarshipId, false);
        assertFalse(disabled.isActive());
        assertEquals(4, whatsAppService.getCoursePosters(bbaCourse.getId(), true).size());
        assertEquals(5, whatsAppService.getCoursePosters(bbaCourse.getId(), false).size());

        // Replace Specialization Poster file
        UUID specId = created.get(1).getId();
        MockMultipartFile replacementFile = new MockMultipartFile("file", "spec_v2.png", "image/png", new byte[]{9, 9, 9});
        CoursePosterDTO replaced = whatsAppService.replaceCoursePosterFile(
                bbaCourse.getId(), specId, replacementFile, "Specialization Poster V2", "Updated", "Brochure");
        assertEquals("Specialization Poster V2", replaced.getDisplayName());
        verify(fileStorageService).deleteFile("/uploads/courses/bba/specialization.png");

        // Delete Campus Poster
        UUID campusId = created.get(4).getId();
        whatsAppService.deleteCoursePoster(bbaCourse.getId(), campusId);
        verify(fileStorageService).deleteFile("/uploads/courses/bba/campus.png");
        assertEquals(4, whatsAppService.getCoursePosters(bbaCourse.getId(), false).size());
    }

    @Test
    void globalTemplateAndCourseOverride_ShouldResolveWithPrecedenceAcrossCoursesAndEnforceRbac() throws Exception {
        // Without WHATSAPP_TEMPLATE_GLOBAL_MANAGE -> denied
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "counselor_initiator",
                        "N/A",
                        List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("COURSE_WHATSAPP_MESSAGE_CREATE"))));

        com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageRequest globalReq =
                com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageRequest.builder()
                        .scope(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL)
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .title("Global Intro")
                        .messageBody("Hello {{studentName}}, welcome to {{courseName}} (Fee: {{courseFees}}, Duration: {{courseDuration}}). Counselor: {{academicCounselorName}}.")
                        .enabled(true)
                        .build();

        org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.security.access.AccessDeniedException.class,
                () -> whatsAppService.createMessage(globalReq));

        // With WHATSAPP_TEMPLATE_GLOBAL_MANAGE -> allowed
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin_user",
                        "N/A",
                        List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("WHATSAPP_TEMPLATE_GLOBAL_MANAGE"))));

        when(messageRepository.findByTemplateScopeAndMessageType(
                com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL,
                WhatsAppMessageType.COURSE_INTRODUCTION)).thenReturn(Optional.empty());
        when(messageRepository.save(any(CourseWhatsAppMessage.class))).thenAnswer(inv -> {
            CourseWhatsAppMessage m = inv.getArgument(0);
            if (m.getId() == null) m.setId(UUID.randomUUID());
            m.syncScopeFields();
            return m;
        });

        com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageResponse createdGlobal = whatsAppService.createMessage(globalReq);
        assertEquals(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL, createdGlobal.getScope());
        assertNull(createdGlobal.getCourseId());

        // Use this single GLOBAL template across BBA, BCA, and a newly created MBA course (Course C)
        Course mbaCourse = Course.builder()
                .courseName("MBA Core Dual")
                .courseCode("MBA-03")
                .duration(2)
                .durationUnit("Years")
                .fees(150000.0)
                .programs(new HashSet<>(Set.of(ugProgram)))
                .build();
        mbaCourse.setId(UUID.randomUUID());

        CourseWhatsAppMessage globalEntity = CourseWhatsAppMessage.builder()
                .templateScope(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL)
                .scopeKey(CourseWhatsAppMessage.GLOBAL_SCOPE_KEY)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .title("Global Intro")
                .messageBody(globalReq.getMessageBody())
                .enabled(true)
                .build();
        globalEntity.setId(createdGlobal.getId());

        CourseWhatsAppMessage bbaOverride = CourseWhatsAppMessage.builder()
                .templateScope(com.app.datadistribution.enums.WhatsAppTemplateScope.COURSE)
                .scopeKey(bbaCourse.getId().toString())
                .course(bbaCourse)
                .program(ugProgram)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .title("BBA Specialized Intro")
                .messageBody("Special BBA track for {{studentName}} in {{courseName}}.")
                .enabled(true)
                .build();
        bbaOverride.setId(UUID.randomUUID());

        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(any())).thenAnswer(inv -> {
            java.util.Collection<UUID> ids = inv.getArgument(0);
            List<Course> list = new java.util.ArrayList<>();
            if (ids.contains(bbaCourse.getId())) list.add(bbaCourse);
            if (ids.contains(bcaCourse.getId())) list.add(bcaCourse);
            if (ids.contains(mbaCourse.getId())) list.add(mbaCourse);
            return list;
        });
        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(
                any(),
                eq(WhatsAppMessageType.COURSE_INTRODUCTION)))
                .thenReturn(List.of(bbaOverride));
        when(messageRepository.findByTemplateScopeAndMessageTypeAndIsDeletedFalse(
                com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL,
                WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(Optional.of(globalEntity));

        MultiCourseWhatsAppPrepareResponse res = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId(), mbaCourse.getId()))
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .build());

        assertEquals(3, res.getItems().size());
        // Course A uses Course-specific override
        assertTrue(res.getItems().get(0).isValid());
        assertEquals(com.app.datadistribution.enums.WhatsAppTemplateScope.COURSE, res.getItems().get(0).getTemplateScope());
        assertEquals("COURSE", res.getItems().get(0).getTemplateResolutionSource());
        assertTrue(res.getItems().get(0).getRenderedMessage().contains("Special BBA track"));

        // Course B & newly created Course C dynamically use the single Global template with their own Fees/Duration
        assertTrue(res.getItems().get(1).isValid());
        assertEquals(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL, res.getItems().get(1).getTemplateScope());
        assertEquals("GLOBAL", res.getItems().get(1).getTemplateResolutionSource());
        assertTrue(res.getItems().get(1).getRenderedMessage().contains("BCA AI & ML"));

        assertTrue(res.getItems().get(2).isValid());
        assertEquals(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL, res.getItems().get(2).getTemplateScope());
        assertTrue(res.getItems().get(2).getRenderedMessage().contains("MBA Core Dual"));
        assertTrue(res.getItems().get(2).getRenderedMessage().contains("150,000"));

        // Disable global template -> Course B (without override) fails cleanly while Course A override remains valid
        globalEntity.setEnabled(false);
        MultiCourseWhatsAppPrepareResponse afterDisable = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId()))
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .build());

        assertTrue(afterDisable.getItems().get(0).isValid());
        assertFalse(afterDisable.getItems().get(1).isValid());
        assertTrue(afterDisable.getItems().get(1).getValidationError().contains("Global"));
        assertTrue(afterDisable.getItems().get(1).getValidationError().contains("disabled"));
    }

    @Test
    void independentPosterSelection_AllowsAnyPosterForCourseAndRejectsCrossCoursePoster() throws Exception {
        CourseImage bbaPoster1 = CourseImage.builder()
                .course(bbaCourse).imageUrl("/uploads/courses/bba/p1.png").displayName("Admission").displayOrder(0).active(true).build();
        bbaPoster1.setId(UUID.randomUUID());
        CourseImage bbaPoster2 = CourseImage.builder()
                .course(bbaCourse).imageUrl("/uploads/courses/bba/p2.png").displayName("Scholarship").displayOrder(1).active(true).build();
        bbaPoster2.setId(UUID.randomUUID());
        CourseImage bcaPoster1 = CourseImage.builder()
                .course(bcaCourse).imageUrl("/uploads/courses/bca/p1.png").displayName("BCA Lab").displayOrder(0).active(true).build();
        bcaPoster1.setId(UUID.randomUUID());

        CourseWhatsAppMessage globalIntro = CourseWhatsAppMessage.builder()
                .templateScope(com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL)
                .scopeKey(CourseWhatsAppMessage.GLOBAL_SCOPE_KEY)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .messageBody("Hello {{studentName}}, details for {{courseName}}.")
                .enabled(true)
                .build();
        globalIntro.setId(UUID.randomUUID());

        when(leadRepository.findById(lead.getId())).thenReturn(Optional.of(lead));
        when(courseRepository.findAllById(any())).thenAnswer(inv -> {
            java.util.Collection<UUID> ids = inv.getArgument(0);
            List<Course> list = new java.util.ArrayList<>();
            if (ids.contains(bbaCourse.getId())) list.add(bbaCourse);
            if (ids.contains(bcaCourse.getId())) list.add(bcaCourse);
            return list;
        });
        when(messageRepository.findByCourseIdsAndMessageTypeAndIsDeletedFalse(any(), eq(WhatsAppMessageType.COURSE_INTRODUCTION)))
                .thenReturn(List.of());
        when(messageRepository.findByTemplateScopeAndMessageTypeAndIsDeletedFalse(
                com.app.datadistribution.enums.WhatsAppTemplateScope.GLOBAL, WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(Optional.of(globalIntro));

        when(courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(bbaCourse.getId()))
                .thenReturn(List.of(bbaPoster1, bbaPoster2));
        when(courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(bcaCourse.getId()))
                .thenReturn(List.of(bcaPoster1));
        when(fileStorageService.exists(any())).thenReturn(true);

        // 1) Multi-poster course without pinned default starts unselected while returning all 2 active posters
        MultiCourseWhatsAppPrepareResponse initialRes = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId()))
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .build());

        PreparedCourseWhatsAppMessageDTO bbaItem = initialRes.getItems().get(0);
        assertTrue(bbaItem.isValid());
        assertEquals(2, bbaItem.getAvailablePosters().size());
        assertNull(bbaItem.getPosterImageId());
        assertFalse(bbaItem.isHasPoster());

        // 2) Explicitly select Poster #2 for BBA while using Global template
        MultiCourseWhatsAppPrepareResponse chosenRes = whatsAppService.prepareMultiCourseMessages(
                lead.getId(),
                MultiCourseWhatsAppPrepareRequest.builder()
                        .courseIds(List.of(bbaCourse.getId(), bcaCourse.getId()))
                        .selectedPosterIds(java.util.Map.of(bbaCourse.getId(), bbaPoster2.getId()))
                        .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                        .build());

        assertTrue(chosenRes.getItems().get(0).isHasPoster());
        assertEquals(bbaPoster2.getId(), chosenRes.getItems().get(0).getPosterImageId());
        assertEquals("Scholarship", chosenRes.getItems().get(0).getPosterDisplayName());
        assertEquals(bcaPoster1.getId(), chosenRes.getItems().get(1).getPosterImageId());

        // 3) Cross-course poster tampering rejected cleanly
        when(courseImageRepository.findByIdAndCourseIdAndIsDeletedFalse(bcaPoster1.getId(), bbaCourse.getId()))
                .thenReturn(Optional.empty());
        org.junit.jupiter.api.Assertions.assertThrows(
                com.app.datadistribution.exception.BadRequestException.class,
                () -> whatsAppService.prepareMultiCourseMessages(
                        lead.getId(),
                        MultiCourseWhatsAppPrepareRequest.builder()
                                .courseIds(List.of(bbaCourse.getId()))
                                .selectedPosterIds(java.util.Map.of(bbaCourse.getId(), bcaPoster1.getId()))
                                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                                .build()));
    }
}
