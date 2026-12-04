package com.app.datadistribution.integration.meta;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseAlias;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.enums.Status;
import com.app.datadistribution.integration.meta.dto.MetaLeadFieldDataDTO;
import com.app.datadistribution.integration.meta.service.MetaCampaignCourseResolver;
import com.app.datadistribution.integration.meta.service.MetaCampaignCourseResolver.MetaCourseResolutionResult;
import com.app.datadistribution.repository.CourseAliasRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseTypeRepository;

import jakarta.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Database-backed integration test verifying dynamic Course Master resolution
 * using real JPA repositories and MySQL persistence (auto-rolled back per test).
 */
@SpringBootTest
@Transactional
class MetaDynamicCourseMasterDbIntegrationTest {

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private CourseAliasRepository courseAliasRepository;

    @Autowired
    private CourseTypeRepository courseTypeRepository;

    @Autowired
    private MetaCampaignCourseResolver resolver;

    @Autowired
    private EntityManager entityManager;

    private CourseType ensureTestCourseType() {
        return courseTypeRepository.findAll().stream()
                .filter(ct -> !ct.isDeleted())
                .findFirst()
                .orElseGet(() -> courseTypeRepository.save(CourseType.builder()
                        .name("TEST_DEGREE_" + UUID.randomUUID().toString().substring(0, 6))
                        .status(Status.ACTIVE)
                        .build()));
    }

    @Test
    @DisplayName("Requirement 30: All 97+ active Course Master records in DB are dynamically searchable via Form, Ad, and Campaign")
    void testAllActiveCatalogCoursesAreDynamicallySearchable() {
        CourseType ct = ensureTestCourseType();
        List<Course> existingActive = courseRepository.findByStatusAndIsDeletedFalseOrderByCourseNameAsc(Status.ACTIVE);
        int needed = Math.max(0, 97 - existingActive.size());

        List<Course> created = new ArrayList<>();
        String[] streams = {"Biotechnology", "Microbiology", "Robotics", "Cybersecurity", "DataAnalytics",
                "Bioinformatics", "SupplyChain", "Mechatronics", "Geoinformatics", "Forensics", "Agribusiness", "Astrophysics"};
        String[] levels = {"B.Sc", "M.Sc", "B.Tech", "M.Tech", "Diploma", "MBA", "BBA", "B.Com", "LL.B"};

        int idx = 0;
        for (int i = 0; i < needed; i++) {
            String level = levels[i % levels.length];
            String stream = streams[(i / levels.length) % streams.length];
            int cohort = (idx++) + 100;
            String code = "RU_" + level.replace(".", "") + "_" + stream.toUpperCase() + "_" + cohort;
            String name = level + " " + stream + " Track " + cohort;
            created.add(Course.builder()
                    .courseName(name)
                    .courseCode(code)
                    .description("Dynamic catalog test course " + cohort)
                    .duration(3)
                    .durationUnit("Years")
                    .fees(50000.0)
                    .courseType(ct)
                    .status(Status.ACTIVE)
                    .build());
        }
        if (!created.isEmpty()) {
            courseRepository.saveAll(created);
            entityManager.flush();
            entityManager.clear();
        }

        List<Course> allActive = courseRepository.findByStatusAndIsDeletedFalseOrderByCourseNameAsc(Status.ACTIVE);
        assertTrue(allActive.size() >= 97, "Expected at least 97 active courses in DB, found " + allActive.size());

        for (Course course : allActive) {
            // 1) Form answer by exact courseName
            MetaCourseResolutionResult formNameRes = resolver.resolve(
                    "Generic Multi Campaign",
                    "Generic Ad",
                    null,
                    List.of(new MetaLeadFieldDataDTO("Which program are you interested in?", List.of(course.getCourseName())))
            );
            assertTrue(formNameRes.isSuccess(), "Failed form name match for course: " + course.getCourseName());
            assertEquals(course.getId(), formNameRes.getCourse().getId());
            assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, formNameRes.getMappingMethod());

            // 2) Form answer by courseCode
            MetaCourseResolutionResult formCodeRes = resolver.resolve(
                    null,
                    null,
                    null,
                    List.of(new MetaLeadFieldDataDTO("Interested Course", List.of(course.getCourseCode())))
            );
            assertTrue(formCodeRes.isSuccess(), "Failed form code match for code: " + course.getCourseCode());
            assertEquals(course.getId(), formCodeRes.getCourse().getId());

            // 3) Ad name resolution using exact course code
            MetaCourseResolutionResult adRes = resolver.resolve(
                    null,
                    course.getCourseCode() + " Admission 2027",
                    null,
                    List.of(new MetaLeadFieldDataDTO("full_name", List.of("Test Student")))
            );
            assertTrue(adRes.isSuccess(), "Failed ad name match for code: " + course.getCourseCode());
            assertEquals(course.getId(), adRes.getCourse().getId());
            assertEquals(MetaCourseResolutionResult.ResolutionMethod.AD_NAME, adRes.getMappingMethod());

            // 4) Campaign name resolution using course code
            MetaCourseResolutionResult campRes = resolver.resolve(
                    "RU_LG_" + course.getCourseCode() + "_12-11-26",
                    null,
                    null,
                    null
            );
            assertTrue(campRes.isSuccess(), "Failed campaign match for code: " + course.getCourseCode());
            assertEquals(course.getId(), campRes.getCourse().getId());
            assertEquals(MetaCourseResolutionResult.ResolutionMethod.CAMPAIGN_NAME, campRes.getMappingMethod());
        }
    }

    @Test
    @DisplayName("Requirement 31: Newly inserted Course Master record and DB alias become immediately resolvable with zero code changes")
    void testNewlyAddedCourseAndAliasImmediatelyResolvable() {
        CourseType ct = ensureTestCourseType();

        // Inactive course must NOT resolve
        Course inactiveCourse = courseRepository.save(Course.builder()
                .courseName("Dormant Quantum Architecture")
                .courseCode("DORMANT_QA")
                .duration(2)
                .durationUnit("Years")
                .fees(60000.0)
                .courseType(ct)
                .status(Status.INACTIVE)
                .build());
        entityManager.flush();

        MetaCourseResolutionResult inactiveRes = resolver.resolve(
                null,
                "Dormant Quantum Architecture Admission",
                null,
                List.of(new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("DORMANT_QA")))
        );
        assertFalse(inactiveRes.isSuccess());
        assertNull(inactiveRes.getCourse());
        assertNotNull(inactiveCourse.getId());

        // Insert brand-new active course tomorrow -> immediately resolvable without code change
        Course newCourse = courseRepository.save(Course.builder()
                .courseName("B.Tech Aerospace Avionics")
                .courseCode("BTECH_AERO_AVN")
                .duration(4)
                .durationUnit("Years")
                .fees(120000.0)
                .courseType(ct)
                .status(Status.ACTIVE)
                .build());

        courseAliasRepository.save(CourseAlias.builder()
                .course(newCourse)
                .aliasName("Aero Avionics UG")
                .normalizedAlias("aero avionics ug")
                .active(true)
                .build());
        entityManager.flush();
        entityManager.clear();

        MetaCourseResolutionResult byFormAlias = resolver.resolve(
                "RU_LG_GENERIC_12-11-26",
                "Some Creative Ad",
                null,
                List.of(new MetaLeadFieldDataDTO("Which program are you interested in?", List.of("Aero Avionics UG")))
        );
        assertTrue(byFormAlias.isSuccess());
        assertEquals(newCourse.getId(), byFormAlias.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER, byFormAlias.getMappingMethod());

        MetaCourseResolutionResult byAdName = resolver.resolve(
                null,
                "B.Tech Aerospace Avionics Admission 2027",
                null,
                null
        );
        assertTrue(byAdName.isSuccess());
        assertEquals(newCourse.getId(), byAdName.getCourse().getId());
        assertEquals(MetaCourseResolutionResult.ResolutionMethod.AD_NAME, byAdName.getMappingMethod());
    }
}
