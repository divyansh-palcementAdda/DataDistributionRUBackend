package com.app.datadistribution.integration.meta;

import java.util.Collections;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

import com.app.datadistribution.dto.lead.LeadMatchResult;
import com.app.datadistribution.dto.lead.LeadRequest;
import com.app.datadistribution.dto.lead.LeadResponse;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseAlias;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.Status;
import com.app.datadistribution.integration.meta.config.MetaProperties;
import com.app.datadistribution.integration.meta.dto.MetaAdDTO;
import com.app.datadistribution.integration.meta.dto.MetaCampaignDTO;
import com.app.datadistribution.integration.meta.dto.MetaLeadFieldDataDTO;
import com.app.datadistribution.integration.meta.dto.MetaLeadResponseDTO;
import com.app.datadistribution.integration.meta.entity.MetaWebhookEvent;
import com.app.datadistribution.integration.meta.entity.MetaWebhookEventStatus;
import com.app.datadistribution.integration.meta.repository.MetaWebhookEventRepository;
import com.app.datadistribution.integration.meta.service.MetaCampaignCourseResolver;
import com.app.datadistribution.integration.meta.service.MetaCampaignCourseResolver.MetaCourseResolutionResult;
import com.app.datadistribution.integration.meta.service.impl.MetaLeadIngestionServiceImpl;
import com.app.datadistribution.integration.meta.service.interfaces.IMetaGraphApiService;
import com.app.datadistribution.mapper.LeadMapper;
import com.app.datadistribution.repository.CourseAliasRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.interfaces.ILeadDeduplicationService;
import com.app.datadistribution.service.interfaces.ILeadService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class MetaIntelligentCourseMappingTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private CourseAliasRepository courseAliasRepository;

    @Mock
    private MetaProperties metaProperties;

    @Mock
    private MetaWebhookEventRepository eventRepository;

    @Mock
    private IMetaGraphApiService metaGraphApiService;

    @Mock
    private ILeadService leadService;

    @Mock
    private LeadSourceRepository leadSourceRepository;

    @Mock
    private ProgramRepository programRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ILeadDeduplicationService deduplicationService;

    @Mock
    private LeadMapper leadMapper;

    private MetaCampaignCourseResolver resolver;
    private MetaLeadIngestionServiceImpl ingestionService;

    private Course mbaCourse;
    private Course mscFoodCourse;
    private Course maPsyCourse;
    private Course bscCsCourse;
    private Course mfmCourse;
    private Course mDesignCourse;
    private Course bmltCourse;
    private Course dmltCourse;
    private Course dxrtCourse;

    private User systemUser;
    private LeadSource metaSource;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        mbaCourse = Course.builder().courseName("MBA Core").courseCode("MBA_CORE").status(Status.ACTIVE).build();
        mbaCourse.setId(UUID.randomUUID());

        mscFoodCourse = Course.builder().courseName("M.Sc Food Technology").courseCode("MSC_FOOD").status(Status.ACTIVE).build();
        mscFoodCourse.setId(UUID.randomUUID());

        maPsyCourse = Course.builder().courseName("MA Psychology").courseCode("MA_PSY").status(Status.ACTIVE).build();
        maPsyCourse.setId(UUID.randomUUID());

        bscCsCourse = Course.builder().courseName("B.Sc Computer Science").courseCode("BSC_CS").status(Status.ACTIVE).build();
        bscCsCourse.setId(UUID.randomUUID());

        mfmCourse = Course.builder().courseName("Master of Fashion Management").courseCode("MFM").status(Status.ACTIVE).build();
        mfmCourse.setId(UUID.randomUUID());

        mDesignCourse = Course.builder().courseName("Master of Design").courseCode("M_DES").status(Status.ACTIVE).build();
        mDesignCourse.setId(UUID.randomUUID());

        bmltCourse = Course.builder().courseName("Bachelor in Medical Laboratory Technology").courseCode("BMLT").status(Status.ACTIVE).build();
        bmltCourse.setId(UUID.randomUUID());

        dmltCourse = Course.builder().courseName("Diploma in Medical Laboratory Technology").courseCode("DMLT").status(Status.ACTIVE).build();
        dmltCourse.setId(UUID.randomUUID());

        dxrtCourse = Course.builder().courseName("Diploma in X-Ray Technology").courseCode("DXRT").status(Status.ACTIVE).build();
        dxrtCourse.setId(UUID.randomUUID());

        resolver = new MetaCampaignCourseResolver(courseRepository, courseAliasRepository);
        lenient().when(courseAliasRepository.findAllActiveAliases()).thenReturn(Collections.emptyList());
        ingestionService = new MetaLeadIngestionServiceImpl(
                metaProperties,
                eventRepository,
                metaGraphApiService,
                leadService,
                leadSourceRepository,
                courseRepository,
                programRepository,
                userRepository,
                resolver,
                deduplicationService,
                leadMapper
        );

        systemUser = User.builder().username("superadmin").email("superadmin@datadistribution.com").build();
        systemUser.setId(UUID.randomUUID());

        metaSource = LeadSource.builder().name("Meta Ads").code("META_ADS").build();
        metaSource.setId(UUID.randomUUID());

        lenient().when(courseRepository.findByStatusAndIsDeletedFalseOrderByCourseNameAsc(Status.ACTIVE))
                .thenReturn(List.of(
                        mbaCourse, mscFoodCourse, maPsyCourse, bscCsCourse,
                        mfmCourse, mDesignCourse, bmltCourse, dmltCourse, dxrtCourse
                ));

        lenient().when(metaProperties.getSystemUsername()).thenReturn("superadmin");
        lenient().when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(systemUser));
        lenient().when(leadSourceRepository.findByCodeIgnoreCase("META_ADS")).thenReturn(Optional.of(metaSource));
        lenient().when(courseRepository.findById(any())).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            return List.of(mbaCourse, mscFoodCourse, maPsyCourse, bscCsCourse, mfmCourse, mDesignCourse, bmltCourse, dmltCourse, dxrtCourse)
                    .stream().filter(c -> c.getId().equals(id)).findFirst();
        });
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // =========================================================================
    // SECTION 1: Single-course Campaign Tests (Phase 2 & Phase 10)
    // =========================================================================

    @Test
    @DisplayName("Single-course: RU_LG_MSc_Food_12-11-26 maps to M.Sc Food Technology")
    void testSingleCourseCampaign_MScFood() {
        MetaCourseResolutionResult result = resolver.resolve("RU_LG_MSc_Food_12-11-26", Collections.emptyList());
        assertTrue(result.isSuccess());
        assertEquals(mscFoodCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.CAMPAIGN_NAME, result.getMappingMethod());
        assertFalse(result.isMultiCourseCampaign());
    }

    @Test
    @DisplayName("Single-course: RU_LG_MBA_CORE_12-11-26 maps to MBA Core")
    void testSingleCourseCampaign_MbaCore() {
        MetaCourseResolutionResult result = resolver.resolve("RU_LG_MBA_CORE_12-11-26", Collections.emptyList());
        assertTrue(result.isSuccess());
        assertEquals(mbaCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.CAMPAIGN_NAME, result.getMappingMethod());
    }

    @Test
    @DisplayName("Single-course: RU_LG_MA_Psy_21-10-2026 maps to MA Psychology")
    void testSingleCourseCampaign_MaPsy() {
        MetaCourseResolutionResult result = resolver.resolve("RU_LG_MA_Psy_21-10-2026", Collections.emptyList());
        assertTrue(result.isSuccess());
        assertEquals(maPsyCourse.getId(), result.getCourse().getId());
    }

    @Test
    @DisplayName("Single-course: RU_BA_BSC_CS_12-10-2026 maps to B.Sc Computer Science")
    void testSingleCourseCampaign_BscCs() {
        MetaCourseResolutionResult result = resolver.resolve("RU_BA_BSC_CS_12-10-2026", Collections.emptyList());
        assertTrue(result.isSuccess());
        assertEquals(bscCsCourse.getId(), result.getCourse().getId());
    }

    @Test
    @DisplayName("Campaign prefixes and date suffixes do not affect single-course resolution")
    void testCampaignPrefixAndDateSuffixInsensitivity() {
        // Various date formats
        assertTrue(resolver.resolve("RU_LG_MBA_CORE_12-11-26", null).isSuccess());
        assertTrue(resolver.resolve("RU_BA_MBA_CORE 14 NOV", null).isSuccess());
        assertTrue(resolver.resolve("MBA_CORE_21-10-2026", null).isSuccess());
        assertTrue(resolver.resolve("MBA Core Admission 2027", null).isSuccess());
        assertTrue(resolver.resolve("MBA Core Lead Generation", null).isSuccess());
    }

    // =========================================================================
    // SECTION 2: Multi-course Campaign Tests (Phase 2 & Phase 10)
    // =========================================================================

    @Test
    @DisplayName("Multi-course: BMLT/DMLT/DXRT campaign with DMLT answer maps to DMLT")
    void testMultiCourseCampaign_WithDmltAnswer() {
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("full_name", List.of("Rajesh Kumar")),
                new MetaLeadFieldDataDTO("phone_number", List.of("+919876543210")),
                new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("DMLT"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", fieldData);
        assertTrue(result.isSuccess());
        assertTrue(result.isMultiCourseCampaign());
        assertEquals(dmltCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, result.getMappingMethod());
    }

    @Test
    @DisplayName("Multi-course: BMLT/DMLT/DXRT campaign with BMLT answer maps to BMLT")
    void testMultiCourseCampaign_WithBmltAnswer() {
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("which_program_are_you_interested_in?", List.of("BMLT"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", fieldData);
        assertTrue(result.isSuccess());
        assertEquals(bmltCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, result.getMappingMethod());
    }

    @Test
    @DisplayName("Multi-course: BMLT/DMLT/DXRT campaign with DXRT answer maps to DXRT")
    void testMultiCourseCampaign_WithDxrtAnswer() {
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("select your preferred course", List.of("DXRT"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", fieldData);
        assertTrue(result.isSuccess());
        assertEquals(dxrtCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, result.getMappingMethod());
    }

    @Test
    @DisplayName("Multi-course: Missing answer leaves course UNRESOLVED without picking random course")
    void testMultiCourseCampaign_MissingAnswer() {
        // Multi-course campaign, but no course question answered
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("full_name", List.of("Anita Roy")),
                new MetaLeadFieldDataDTO("phone_number", List.of("9876543211"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", fieldData);
        assertFalse(result.isSuccess());
        assertNull(result.getCourse());
        assertTrue(result.isMultiCourseCampaign());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.UNRESOLVED, result.getMappingMethod());
        assertEquals(MetaCourseResolutionResult.Status.MULTI_COURSE_MISSING_ANSWER, result.getStatus());
        assertTrue(result.getMappingReason().contains("Multi-course campaign"));
        assertTrue(result.getMappingReason().contains("answer is missing"));
    }

    @Test
    @DisplayName("Multi-course: Invalid/Unknown answer remains UNRESOLVED")
    void testMultiCourseCampaign_InvalidAnswer() {
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("Aeronautical Engineering"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", fieldData);
        assertFalse(result.isSuccess());
        assertNull(result.getCourse());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.UNRESOLVED, result.getMappingMethod());
        assertTrue(result.getMappingReason().contains("not found in Course Master"));
    }

    @Test
    @DisplayName("Multi-course: MFM/M Design campaign parses both courses")
    void testMultiCourseCampaign_MfmAndMDesign() {
        List<Course> candidates = resolver.extractCampaignCourseCandidates(
                "RU_BA_MFM/M Design_12-10-2026",
                List.of(mfmCourse, mDesignCourse, mbaCourse)
        );
        assertEquals(2, candidates.size());
        assertTrue(candidates.contains(mfmCourse));
        assertTrue(candidates.contains(mDesignCourse));
    }

    // =========================================================================
    // SECTION 3: Conflict Handling (Phase 2 & Phase 5)
    // =========================================================================

    @Test
    @DisplayName("Conflict: Single-course campaign indicated MBA Core but applicant selected B.Sc CS -> Prioritize Form")
    void testSingleCourseCampaign_ConflictResolution() {
        List<MetaLeadFieldDataDTO> fieldData = List.of(
                new MetaLeadFieldDataDTO("which course are you interested in", List.of("B.Sc Computer Science"))
        );

        MetaCourseResolutionResult result = resolver.resolve("RU_LG_MBA_CORE_12-11-26", fieldData);
        assertTrue(result.isSuccess());
        assertEquals(MetaCourseResolutionResult.Status.CONFLICT, result.getStatus());
        assertEquals(bscCsCourse.getId(), result.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, result.getMappingMethod());
        assertTrue(result.getMappingReason().contains("Conflict detected"));
        assertTrue(result.getMappingReason().contains("Prioritizing applicant form choice"));
    }

    // =========================================================================
    // SECTION 4: Ingestion Pipeline & Existing Lead Handling (Phase 6 & Phase 10)
    // =========================================================================

    @Test
    @DisplayName("Ingestion: New lead creates lead with resolved course and stores audit fields in event")
    void testNewLeadIngestion_SetsCourseAndEventAudit() throws Exception {
        MetaWebhookEvent event = MetaWebhookEvent.builder()
                .leadgenId("lead_new_123")
                .status(MetaWebhookEventStatus.PENDING)
                .maxRetries(5)
                .build();

        MetaLeadResponseDTO leadDto = MetaLeadResponseDTO.builder()
                .id("lead_new_123")
                .campaignName("RU_LG_BMLT/DMLT/DXRT 14 NOV")
                .fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Kavita Jain")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("+919988776655")),
                        new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("DMLT"))
                ))
                .build();

        when(metaGraphApiService.retrieveLead("lead_new_123")).thenReturn(leadDto);
        when(deduplicationService.normalizePhone("+919988776655")).thenReturn("+919988776655");
        when(deduplicationService.executeWithPhoneLock(anyString(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(deduplicationService.matchLead(any(), any(), any(), any(), any(), any()))
                .thenReturn(LeadMatchResult.builder().status(LeadMatchResult.MatchStatus.NO_MATCH).build());

        UUID generatedLeadId = UUID.randomUUID();
        when(leadService.createLeadFromExternal(any(LeadRequest.class), eq(systemUser)))
                .thenReturn(LeadResponse.builder().id(generatedLeadId).leadCode("LEAD-KAVITA").build());

        ingestionService.processEvent(event);

        // Verify lead creation call
        ArgumentCaptor<LeadRequest> captor = ArgumentCaptor.forClass(LeadRequest.class);
        verify(leadService).createLeadFromExternal(captor.capture(), eq(systemUser));
        LeadRequest captured = captor.getValue();

        assertEquals(dmltCourse.getId(), captured.getCourseId());
        assertEquals(List.of(dmltCourse.getId()), captured.getInterestedCourseIds());
        assertTrue(captured.getRemarks().contains("Interested Course: Diploma in Medical Laboratory Technology"));
        assertTrue(captured.getRemarks().contains("Course Mapping Method: FORM_ANSWER"));

        // Verify event audit fields
        assertEquals(MetaWebhookEventStatus.PROCESSED, event.getStatus());
        assertEquals(generatedLeadId, event.getLeadId());
        assertEquals("LEAD-KAVITA", event.getLeadCode());
        assertEquals("Which program are you interested in?", event.getCourseQuestion());
        assertEquals("DMLT", event.getCourseAnswer());
        assertEquals(dmltCourse.getId(), event.getResolvedCourseId());
        assertEquals("FORM_ANSWER", event.getMappingMethod());
        assertNotNull(event.getMappingReason());
    }

    @Test
    @DisplayName("Existing Lead Handling: Reuses existing lead, preserves counselor, does not duplicate")
    void testExistingLeadPreservedAndEnriched() throws Exception {
        MetaWebhookEvent event = MetaWebhookEvent.builder()
                .leadgenId("lead_existing_999")
                .status(MetaWebhookEventStatus.PENDING)
                .maxRetries(5)
                .build();

        MetaLeadResponseDTO leadDto = MetaLeadResponseDTO.builder()
                .id("lead_existing_999")
                .campaignName("RU_LG_MBA_CORE_12-11-26")
                .fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Sameer Verma")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("+919111222333"))
                ))
                .build();

        when(metaGraphApiService.retrieveLead("lead_existing_999")).thenReturn(leadDto);
        when(deduplicationService.normalizePhone("+919111222333")).thenReturn("+919111222333");
        when(deduplicationService.executeWithPhoneLock(anyString(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());

        // Existing lead owned by counselor_1 with existing status and code
        User counselor = User.builder().username("counselor_1").build();
        counselor.setId(UUID.randomUUID());

        Lead existingLead = Lead.builder()
                .leadCode("LEAD-EXISTING-01")
                .fullName("Sameer Verma")
                .phoneNumber("+919111222333")
                .assignedTo(counselor)
                .course(null) // empty course initially
                .build();
        existingLead.setId(UUID.randomUUID());

        LeadMatchResult matchResult = LeadMatchResult.builder()
                .status(LeadMatchResult.MatchStatus.EXACT_MATCH)
                .matchedLead(existingLead)
                .newCoursesToAdd(Set.of(mbaCourse))
                .build();

        when(deduplicationService.matchLead(any(), any(), any(), any(), any(), any())).thenReturn(matchResult);

        // enrichAndSaveMatchedLead populates missing course and preserves counselor
        Lead enrichedLead = Lead.builder()
                .leadCode(existingLead.getLeadCode())
                .fullName(existingLead.getFullName())
                .phoneNumber(existingLead.getPhoneNumber())
                .assignedTo(counselor)
                .course(mbaCourse)
                .build();
        enrichedLead.setId(existingLead.getId());

        when(deduplicationService.enrichAndSaveMatchedLead(eq(existingLead), any(), eq(matchResult), eq(systemUser), anyString()))
                .thenReturn(enrichedLead);

        when(leadMapper.toDto(enrichedLead)).thenReturn(LeadResponse.builder()
                .id(enrichedLead.getId())
                .leadCode(enrichedLead.getLeadCode())
                .build());

        ingestionService.processEvent(event);

        // Verify createLeadFromExternal was NEVER called (no duplicate created!)
        verify(leadService, never()).createLeadFromExternal(any(), any());
        verify(deduplicationService).enrichAndSaveMatchedLead(eq(existingLead), any(), eq(matchResult), eq(systemUser), anyString());

        // Verify event was marked PROCESSED referencing the existing lead
        assertEquals(MetaWebhookEventStatus.PROCESSED, event.getStatus());
        assertEquals(existingLead.getId(), event.getLeadId());
        assertEquals("LEAD-EXISTING-01", event.getLeadCode());
        assertEquals(mbaCourse.getId(), event.getResolvedCourseId());
        assertEquals("CAMPAIGN_NAME", event.getMappingMethod());
    }

    // =========================================================================
    // SECTION 5: Form Answer Extraction, Normalization, Multi-value & DB Aliases
    // =========================================================================

    @Test
    @DisplayName("Form Answer: Exact, case-insensitive, whitespace-normalized, singular 'value' payload, and DB alias matching")
    void testFormAnswer_NormalizationSingularValueAndDbAlias() {
        // 1 & 2 & 3: Case-insensitive + extra whitespace + punctuation variations on question & answer
        MetaCourseResolutionResult res1 = resolver.resolve("Generic Campaign", "Generic Ad", null, List.of(
                new MetaLeadFieldDataDTO("  which program are you interested in ? ", List.of("   mba   core  "))
        ));
        assertTrue(res1.isSuccess());
        assertEquals(mbaCourse.getId(), res1.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, res1.getMappingMethod());

        // Singular "value" field shape (instead of "values")
        MetaLeadFieldDataDTO singularField = MetaLeadFieldDataDTO.builder()
                .name("Course of Interest")
                .value("M.Sc Food Technology")
                .build();
        MetaCourseResolutionResult res2 = resolver.resolve(null, null, null, List.of(singularField));
        assertTrue(res2.isSuccess());
        assertEquals(mscFoodCourse.getId(), res2.getCourse().getId());

        // DB-backed CourseAlias (no hardcoded map)
        CourseAlias alias = CourseAlias.builder()
                .course(mDesignCourse)
                .aliasName("Fashion and Design")
                .normalizedAlias("fashion and design")
                .active(true)
                .build();
        when(courseAliasRepository.findAllActiveAliases()).thenReturn(List.of(alias));

        MetaCourseResolutionResult res3 = resolver.resolve("Unknown Campaign", "Unknown Ad", null, List.of(
                new MetaLeadFieldDataDTO("Interested Course", List.of("Fashion and Design"))
        ));
        assertTrue(res3.isSuccess());
        assertEquals(mDesignCourse.getId(), res3.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, res3.getMappingMethod());
    }

    @Test
    @DisplayName("Form Answer: Multiple courses in answer (values list or delimited) stays AMBIGUOUS without guessing first")
    void testFormAnswer_MultipleCourseAnswers_Ambiguous() {
        MetaCourseResolutionResult multiListRes = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", List.of(
                new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("BMLT", "DMLT"))
        ));
        assertFalse(multiListRes.isSuccess());
        assertNull(multiListRes.getCourse());
        assertEquals(MetaCourseResolutionResult.Status.AMBIGUOUS, multiListRes.getStatus());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.UNRESOLVED, multiListRes.getMappingMethod());

        MetaCourseResolutionResult delimitedRes = resolver.resolve("RU_LG_BMLT/DMLT/DXRT 14 NOV", List.of(
                new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("BMLT / DMLT"))
        ));
        assertFalse(delimitedRes.isSuccess());
        assertNull(delimitedRes.getCourse());
        assertEquals(MetaCourseResolutionResult.Status.AMBIGUOUS, delimitedRes.getStatus());
    }

    @Test
    @DisplayName("Form Answer: Explicit unknown form answer is NOT overridden by single-course Ad or Campaign")
    void testFormAnswer_UnknownAnswerNotOverriddenByAdOrCampaign() {
        MetaCourseResolutionResult res = resolver.resolve(
                "RU_LG_MBA_CORE_12-11-26",
                "MBA Core Admission 2027",
                "Admissions Form",
                List.of(new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("Aerospace Robotics")))
        );
        assertFalse(res.isSuccess());
        assertNull(res.getCourse());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.UNRESOLVED, res.getMappingMethod());
        assertEquals(MetaCourseResolutionResult.Status.NO_MATCH, res.getStatus());
    }

    // =========================================================================
    // SECTION 6: Strict Priority (FORM_ANSWER > AD_NAME > CAMPAIGN_NAME) & Ad Name Tests
    // =========================================================================

    @Test
    @DisplayName("Ad Name Resolution: Resolves exact, code, underscored, hyphenated ad names when form answer missing")
    void testAdNameResolution_FormatsAndPriority() {
        // Ad name beats campaign name when form answer is missing
        MetaCourseResolutionResult adWins = resolver.resolve(
                "RU_LG_MBA_CORE_12-11-26",
                "MSc_Food_Technology_Admission",
                null,
                Collections.emptyList()
        );
        assertTrue(adWins.isSuccess());
        assertEquals(mscFoodCourse.getId(), adWins.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.AD_NAME, adWins.getMappingMethod());

        // Course code in Ad Name ("BMLT Admission")
        MetaCourseResolutionResult codeAd = resolver.resolve(
                null,
                "BMLT Admission 2027",
                null,
                Collections.emptyList()
        );
        assertTrue(codeAd.isSuccess());
        assertEquals(bmltCourse.getId(), codeAd.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.AD_NAME, codeAd.getMappingMethod());

        // Hyphenated course name in Ad Name ("B-Sc-Computer-Science-Admission")
        MetaCourseResolutionResult hyphenAd = resolver.resolve(
                null,
                "B-Sc-Computer-Science-Admission",
                null,
                Collections.emptyList()
        );
        assertTrue(hyphenAd.isSuccess());
        assertEquals(bscCsCourse.getId(), hyphenAd.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.AD_NAME, hyphenAd.getMappingMethod());
    }

    @Test
    @DisplayName("Ad Name Safety: Multi-course ad name and substring traps remain AMBIGUOUS/UNRESOLVED")
    void testAdNameSafety_MultiCourseAndSubstringTraps() {
        // Multi-course ad name without form answer -> AMBIGUOUS, not arbitrary pick
        MetaCourseResolutionResult multiAd = resolver.resolve(
                "RU_LG_BMLT/DMLT/DXRT 14 NOV",
                "RU_BMLT_DMLT_DXRT_ADMISSION",
                null,
                Collections.emptyList()
        );
        assertFalse(multiAd.isSuccess());
        assertNull(multiAd.getCourse());
        assertEquals(MetaCourseResolutionResult.Status.AMBIGUOUS, multiAd.getStatus());

        // Substring traps (MBA inside Columbia, MA inside Marketing) -> NO_MATCH
        MetaCourseResolutionResult trapAd = resolver.resolve(
                null,
                "Columbia Campus Marketing Outreach",
                null,
                Collections.emptyList()
        );
        assertFalse(trapAd.isSuccess());
        assertNull(trapAd.getCourse());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.UNRESOLVED, trapAd.getMappingMethod());
    }

    @Test
    @DisplayName("Priority: Form Answer beats both Ad Name and Campaign Name")
    void testStrictPriority_FormBeatsAdAndCampaign() {
        MetaCourseResolutionResult res = resolver.resolve(
                "RU_LG_MBA_CORE_12-11-26",
                "MSc Food Technology Admission",
                "Master Inquiry Form",
                List.of(new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("DMLT")))
        );
        assertTrue(res.isSuccess());
        assertEquals(dmltCourse.getId(), res.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, res.getMappingMethod());
        assertEquals(MetaCourseResolutionResult.Status.CONFLICT, res.getStatus());
    }

    // =========================================================================
    // SECTION 7: Graph API Enrichment Failure Resilience & Manual Course Protection
    // =========================================================================

    @Test
    @DisplayName("Resilience: Ad/Campaign/Form enrichment failures do not discard lead; resolves via remaining metadata")
    void testEnrichmentFailureDoesNotDiscardLead() throws Exception {
        MetaWebhookEvent event = MetaWebhookEvent.builder()
                .leadgenId("lead_enrichment_fail")
                .adId("ad_fail_1")
                .campaignId("camp_fail_1")
                .formId("form_fail_1")
                .status(MetaWebhookEventStatus.PENDING)
                .maxRetries(5)
                .build();

        MetaLeadResponseDTO leadDto = MetaLeadResponseDTO.builder()
                .id("lead_enrichment_fail")
                .adId("ad_fail_1")
                .campaignId("camp_fail_1")
                .formId("form_fail_1")
                .fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Priya Nair")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("+919822334455")),
                        new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("MA Psychology"))
                ))
                .build();

        when(metaGraphApiService.retrieveLead("lead_enrichment_fail")).thenReturn(leadDto);
        when(metaGraphApiService.retrieveAdMetadata("ad_fail_1")).thenThrow(new RuntimeException("Ad lookup 403"));
        when(metaGraphApiService.retrieveCampaignName("camp_fail_1", "ad_fail_1")).thenThrow(new RuntimeException("Campaign lookup 500"));
        when(metaGraphApiService.retrieveFormName("form_fail_1")).thenThrow(new RuntimeException("Form lookup timeout"));
        when(deduplicationService.normalizePhone("+919822334455")).thenReturn("+919822334455");
        when(deduplicationService.executeWithPhoneLock(anyString(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(deduplicationService.matchLead(any(), any(), any(), any(), any(), any()))
                .thenReturn(LeadMatchResult.builder().status(LeadMatchResult.MatchStatus.NO_MATCH).build());

        UUID leadId = UUID.randomUUID();
        when(leadService.createLeadFromExternal(any(LeadRequest.class), eq(systemUser)))
                .thenReturn(LeadResponse.builder().id(leadId).leadCode("LEAD-PRIYA").build());

        ingestionService.processEvent(event);

        ArgumentCaptor<LeadRequest> captor = ArgumentCaptor.forClass(LeadRequest.class);
        verify(leadService).createLeadFromExternal(captor.capture(), eq(systemUser));
        assertEquals(maPsyCourse.getId(), captor.getValue().getCourseId());
        assertEquals(MetaWebhookEventStatus.PROCESSED, event.getStatus());
        assertEquals(maPsyCourse.getId(), event.getResolvedCourseId());
        assertNotNull(event.getMetadataError());
        assertTrue(event.getMetadataError().contains("ad_metadata"));
    }

    @Test
    @DisplayName("Ingestion with Ad Name enrichment: Resolves via AD_NAME when campaign is multi-course and form question absent")
    void testIngestionEnrichesAdNameAndResolvesViaAdName() throws Exception {
        MetaWebhookEvent event = MetaWebhookEvent.builder()
                .leadgenId("lead_ad_only_1")
                .adId("ad_dxrt_only")
                .campaignId("camp_multi")
                .status(MetaWebhookEventStatus.PENDING)
                .maxRetries(5)
                .build();

        MetaLeadResponseDTO leadDto = MetaLeadResponseDTO.builder()
                .id("lead_ad_only_1")
                .adId("ad_dxrt_only")
                .campaignId("camp_multi")
                .fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Vikram Rathore")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("+919811112222"))
                ))
                .build();

        when(metaGraphApiService.retrieveLead("lead_ad_only_1")).thenReturn(leadDto);
        when(metaGraphApiService.retrieveAdMetadata("ad_dxrt_only")).thenReturn(MetaAdDTO.builder()
                .id("ad_dxrt_only")
                .name("DXRT Admission 2027")
                .campaign(MetaCampaignDTO.builder().id("camp_multi").name("RU_LG_BMLT/DMLT/DXRT 14 NOV").build())
                .build());
        when(deduplicationService.normalizePhone("+919811112222")).thenReturn("+919811112222");
        when(deduplicationService.executeWithPhoneLock(anyString(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(deduplicationService.matchLead(any(), any(), any(), any(), any(), any()))
                .thenReturn(LeadMatchResult.builder().status(LeadMatchResult.MatchStatus.NO_MATCH).build());
        when(leadService.createLeadFromExternal(any(LeadRequest.class), eq(systemUser)))
                .thenReturn(LeadResponse.builder().id(UUID.randomUUID()).leadCode("LEAD-VIKRAM").build());

        ingestionService.processEvent(event);

        ArgumentCaptor<LeadRequest> captor = ArgumentCaptor.forClass(LeadRequest.class);
        verify(leadService).createLeadFromExternal(captor.capture(), eq(systemUser));
        assertEquals(dxrtCourse.getId(), captor.getValue().getCourseId());
        assertEquals("AD_NAME", event.getMappingMethod());
        assertEquals("DXRT Admission 2027", event.getAdName());
        assertEquals("RU_LG_BMLT/DMLT/DXRT 14 NOV", event.getCampaignName());
    }

    @Test
    @DisplayName("Existing Lead: Preserves manually assigned course and does not overwrite on Meta re-ingestion")
    void testManualCourseAssignmentNotOverwritten() throws Exception {
        MetaWebhookEvent event = MetaWebhookEvent.builder()
                .leadgenId("lead_manual_keep")
                .status(MetaWebhookEventStatus.PENDING)
                .maxRetries(5)
                .build();

        MetaLeadResponseDTO leadDto = MetaLeadResponseDTO.builder()
                .id("lead_manual_keep")
                .campaignName("RU_LG_MBA_CORE_12-11-26")
                .fieldData(List.of(
                        new MetaLeadFieldDataDTO("full_name", List.of("Manual Lead")),
                        new MetaLeadFieldDataDTO("phone_number", List.of("+919700001111"))
                ))
                .build();

        Lead existingManualLead = Lead.builder()
                .leadCode("LEAD-MANUAL-01")
                .fullName("Manual Lead")
                .phoneNumber("+919700001111")
                .course(bscCsCourse) // manually assigned previously
                .interestedCourses(Set.of(bscCsCourse))
                .build();
        existingManualLead.setId(UUID.randomUUID());

        LeadMatchResult matchResult = LeadMatchResult.builder()
                .status(LeadMatchResult.MatchStatus.EXACT_MATCH)
                .matchedLead(existingManualLead)
                .newCoursesToAdd(Set.of(mbaCourse))
                .build();

        when(metaGraphApiService.retrieveLead("lead_manual_keep")).thenReturn(leadDto);
        when(deduplicationService.normalizePhone("+919700001111")).thenReturn("+919700001111");
        when(deduplicationService.executeWithPhoneLock(anyString(), any())).thenAnswer(inv -> inv.getArgument(1, java.util.function.Supplier.class).get());
        when(deduplicationService.matchLead(any(), any(), any(), any(), any(), any())).thenReturn(matchResult);
        when(deduplicationService.enrichAndSaveMatchedLead(eq(existingManualLead), any(), eq(matchResult), eq(systemUser), anyString()))
                .thenReturn(existingManualLead);
        when(leadMapper.toDto(existingManualLead)).thenReturn(LeadResponse.builder()
                .id(existingManualLead.getId())
                .leadCode("LEAD-MANUAL-01")
                .build());

        ingestionService.processEvent(event);

        assertEquals(bscCsCourse.getId(), existingManualLead.getCourse().getId());
        assertEquals(MetaWebhookEventStatus.PROCESSED, event.getStatus());
        verify(leadService, never()).createLeadFromExternal(any(), any());
    }
}
