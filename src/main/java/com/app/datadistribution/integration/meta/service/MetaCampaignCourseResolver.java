package com.app.datadistribution.integration.meta.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseAlias;
import com.app.datadistribution.enums.Status;
import com.app.datadistribution.integration.meta.dto.MetaLeadFieldDataDTO;
import com.app.datadistribution.repository.CourseAliasRepository;
import com.app.datadistribution.repository.CourseRepository;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/**
 * Dynamically resolves an incoming Meta lead's Interested Course against the live Course Master
 * database records (including course names, course codes, and optional DB-backed course aliases).
 * <p>
 * Strict source precedence:
 * 1. {@link MetaCourseResolutionResult.ResolutionMethod#FORM_ANSWER}
 * 2. {@link MetaCourseResolutionResult.ResolutionMethod#AD_NAME}
 * 3. {@link MetaCourseResolutionResult.ResolutionMethod#CAMPAIGN_NAME}
 * 4. {@link MetaCourseResolutionResult.ResolutionMethod#UNRESOLVED}
 * </p>
 * Never hardcodes course catalogs, course IDs, or static per-course mappings.
 */
@Slf4j
@Component
public class MetaCampaignCourseResolver {

    private final CourseRepository courseRepository;
    private final CourseAliasRepository courseAliasRepository;

    public MetaCampaignCourseResolver(CourseRepository courseRepository) {
        this(courseRepository, null);
    }

    @Autowired
    public MetaCampaignCourseResolver(CourseRepository courseRepository, CourseAliasRepository courseAliasRepository) {
        this.courseRepository = courseRepository;
        this.courseAliasRepository = courseAliasRepository;
    }

    // Normalized question phrases identifying course-selection questions in Meta lead forms
    private static final List<String> COURSE_QUESTION_KEYWORDS = List.of(
            "which program are you interested in",
            "which course are you interested in",
            "select your preferred course",
            "select your preferred program",
            "what program would you like to apply for",
            "what course would you like to apply for",
            "which program would you like to apply for",
            "which course would you like to apply for",
            "interested course",
            "course of interest",
            "program of interest",
            "interested program",
            "preferred course",
            "preferred program",
            "select course",
            "select program",
            "course interested",
            "program interested",
            "what course are you interested in",
            "what program are you interested in",
            "choose your program",
            "choose your course"
    );

    private static final Set<String> STOP_WORDS = Set.of(
            "of", "in", "and", "the", "for", "with", "to", "on", "at", "by"
    );

    // Generic marketing/campaign filler tokens stripped only during campaign/ad cleaning (not from Course Master names)
    private static final Set<String> MARKETING_NOISE_TOKENS = Set.of(
            "admission", "admissions", "lead", "leads", "generation", "leadgen",
            "campaign", "campaigns", "apply", "now", "enquiry", "inquiry",
            "form", "ads", "ad", "creative", "video", "static", "reel", "carousel",
            "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec"
    );

    /**
     * Backward-compatible overload resolving using campaign name and form field_data.
     */
    public MetaCourseResolutionResult resolve(String campaignName, List<MetaLeadFieldDataDTO> fieldData) {
        return resolve(campaignName, null, null, fieldData);
    }

    /**
     * Resolves the corresponding active Course Master entity using strict priority:
     * 1. FORM_ANSWER -> 2. AD_NAME -> 3. CAMPAIGN_NAME -> 4. UNRESOLVED.
     */
    public MetaCourseResolutionResult resolve(
            String campaignName,
            String adName,
            String formName,
            List<MetaLeadFieldDataDTO> fieldData) {

        List<Course> activeCourses = loadActiveCourses();
        if (activeCourses.isEmpty()) {
            log.warn("Course resolution skipped: No active courses exist in Course Master");
            return MetaCourseResolutionResult.noMatch(
                    "No active courses in Course Master",
                    null,
                    null,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    false
            );
        }

        DynamicCourseIndex index = buildDynamicIndex(activeCourses);

        // Extract campaign & ad candidates once for conflict detection and traceability
        List<Course> campaignCandidates = extractTextCourseCandidates(campaignName, index, true);
        boolean isMultiCourseCampaign = campaignCandidates.size() > 1;
        List<Course> adCandidates = extractTextCourseCandidates(adName, index, false);

        // 1. PRIORITY 1: FORM_ANSWER
        FormCourseAnswer formAnswer = extractFormCourseAnswer(fieldData);
        String formQName = formAnswer != null ? formAnswer.getQuestionName() : null;
        String formAnsRaw = formAnswer != null ? formAnswer.getRawAnswer() : null;

        if (formAnswer != null && !formAnswer.getValues().isEmpty()) {
            log.info("Meta form answer extracted: question='{}', answer='{}'", formQName, formAnsRaw);
            TextResolutionOutcome formOutcome = resolveFormAnswerValues(formAnswer.getValues(), index);

            if (formOutcome.status == OutcomeStatus.UNIQUE_MATCH && formOutcome.course != null) {
                Course formCourse = formOutcome.course;
                List<String> conflicts = detectConflicts(formCourse, adCandidates, campaignCandidates);
                if (!conflicts.isEmpty()) {
                    String reason = String.format(
                            "Conflict detected: %s Prioritizing applicant form choice '%s' (matched '%s').",
                            String.join("; ", conflicts), formCourse.getCourseName(), formAnsRaw);
                    log.warn("Meta lead course conflict: {}", reason);
                    return MetaCourseResolutionResult.conflict(
                            formCourse,
                            MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER,
                            formOutcome.confidence,
                            reason,
                            formQName,
                            formAnsRaw,
                            campaignCandidates,
                            adCandidates,
                            isMultiCourseCampaign
                    );
                }

                String reason = String.format(
                        "Resolved course '%s' (%s) from lead form answer '%s'%s",
                        formCourse.getCourseName(),
                        formCourse.getCourseCode(),
                        formAnsRaw,
                        isMultiCourseCampaign ? " (multi-course campaign)" : "");
                log.info("Course resolved from form answer: '{}' -> '{}' ({})",
                        formAnsRaw, formCourse.getCourseName(), formOutcome.confidence);
                return MetaCourseResolutionResult.success(
                        formCourse,
                        MetaCourseResolutionResult.ResolutionMethod.FORM_ANSWER,
                        formOutcome.confidence,
                        reason,
                        formQName,
                        formAnsRaw,
                        campaignCandidates,
                        adCandidates,
                        isMultiCourseCampaign
                );
            }

            if (formOutcome.status == OutcomeStatus.AMBIGUOUS) {
                String candidateNames = formOutcome.candidates.stream()
                        .map(Course::getCourseName)
                        .collect(Collectors.joining(", "));
                String reason = String.format(
                        "Ambiguous form answer '%s' matched multiple courses (%s). Left unresolved for manual review.",
                        formAnsRaw, candidateNames);
                log.warn("Meta lead course unresolved (ambiguous form answer): {}", reason);
                return MetaCourseResolutionResult.ambiguous(
                        reason,
                        formQName,
                        formAnsRaw,
                        campaignCandidates,
                        adCandidates,
                        isMultiCourseCampaign
                );
            }

            // Explicit form answer present, but does not match any active course in Course Master:
            // Do NOT override explicit applicant answer with Ad Name or Campaign Name!
            String reason = isMultiCourseCampaign
                    ? String.format("Applicant selected course '%s' from multi-course campaign (%s) not found in Course Master",
                            formAnsRaw, campaignCandidates.stream().map(Course::getCourseName).collect(Collectors.joining(", ")))
                    : String.format("Applicant selected course '%s' not found in Course Master; did not fall back to ad/campaign to prevent mismatch",
                            formAnsRaw);
            log.warn("Meta lead course unresolved (form answer unmatched): {}", reason);
            return MetaCourseResolutionResult.noMatch(
                    reason,
                    formQName,
                    formAnsRaw,
                    campaignCandidates,
                    adCandidates,
                    isMultiCourseCampaign
            );
        }

        // 2. PRIORITY 2: AD_NAME (only when form answer is missing/empty)
        if (adName != null && !adName.isBlank()) {
            if (adCandidates.size() == 1) {
                Course adCourse = adCandidates.get(0);
                // Check if campaign disagrees with a different single course for traceability
                if (campaignCandidates.size() == 1 && !campaignCandidates.get(0).getId().equals(adCourse.getId())) {
                    String reason = String.format(
                            "Conflict detected: Ad name '%s' matched '%s' while campaign '%s' indicated '%s'. Prioritizing ad name.",
                            adName, adCourse.getCourseName(), campaignName, campaignCandidates.get(0).getCourseName());
                    log.warn("Meta lead ad/campaign conflict: {}", reason);
                    return MetaCourseResolutionResult.conflict(
                            adCourse,
                            MetaCourseResolutionResult.ResolutionMethod.AD_NAME,
                            MetaCourseResolutionResult.Confidence.MEDIUM,
                            reason,
                            formQName,
                            null,
                            campaignCandidates,
                            adCandidates,
                            isMultiCourseCampaign
                    );
                }

                String reason = String.format("Resolved course '%s' (%s) from Meta ad name '%s'",
                        adCourse.getCourseName(), adCourse.getCourseCode(), adName);
                log.info("Course resolved from ad name: '{}' -> '{}'", adName, adCourse.getCourseName());
                return MetaCourseResolutionResult.success(
                        adCourse,
                        MetaCourseResolutionResult.ResolutionMethod.AD_NAME,
                        MetaCourseResolutionResult.Confidence.HIGH,
                        reason,
                        formQName,
                        null,
                        campaignCandidates,
                        adCandidates,
                        isMultiCourseCampaign
                );
            }

            if (adCandidates.size() > 1) {
                String names = adCandidates.stream().map(Course::getCourseName).collect(Collectors.joining(", "));
                String reason = String.format(
                        "Multiple matching courses (%s) found in Meta ad name '%s' with no form answer. Left unresolved for review.",
                        names, adName);
                log.warn("Meta lead course unresolved (ambiguous ad name): {}", reason);
                return MetaCourseResolutionResult.ambiguous(
                        reason,
                        formQName,
                        null,
                        campaignCandidates,
                        adCandidates,
                        isMultiCourseCampaign
                );
            }
        }

        // 3. PRIORITY 3: CAMPAIGN_NAME (when form answer is missing and ad name did not match any course)
        if (campaignCandidates.size() == 1) {
            Course campaignCourse = campaignCandidates.get(0);
            String reason = String.format("Resolved course '%s' (%s) from single-course campaign '%s'",
                    campaignCourse.getCourseName(), campaignCourse.getCourseCode(), campaignName);
            log.info("Course resolved from campaign name: '{}' -> '{}'", campaignName, campaignCourse.getCourseName());
            return MetaCourseResolutionResult.success(
                    campaignCourse,
                    MetaCourseResolutionResult.ResolutionMethod.CAMPAIGN_NAME,
                    MetaCourseResolutionResult.Confidence.MEDIUM,
                    reason,
                    formQName,
                    null,
                    campaignCandidates,
                    adCandidates,
                    false
            );
        }

        if (isMultiCourseCampaign) {
            String names = campaignCandidates.stream().map(Course::getCourseName).collect(Collectors.joining(", "));
            String reason = String.format(
                    "Multi-course campaign (%s) but applicant course selection answer is missing in lead form (ad: '%s')",
                    names, adName != null ? adName : "N/A");
            log.info("Meta lead course unresolved: {}", reason);
            return MetaCourseResolutionResult.multiCourseMissingAnswer(
                    reason,
                    formQName,
                    null,
                    campaignCandidates,
                    adCandidates
            );
        }

        // 4. PRIORITY 4: UNRESOLVED
        String reason = String.format(
                "No matching course found in Course Master (campaign='%s', ad='%s', form='%s')",
                campaignName != null ? campaignName : "N/A",
                adName != null ? adName : "N/A",
                formName != null ? formName : "N/A");
        log.info("No matching course found for Meta lead: {}", reason);
        return MetaCourseResolutionResult.noMatch(
                reason,
                formQName,
                null,
                campaignCandidates,
                adCandidates,
                false
        );
    }

    /**
     * Backward-compatible method resolving course only from campaign name.
     */
    public CourseResolutionResult resolveCourse(String campaignName) {
        if (campaignName == null || campaignName.trim().isBlank()) {
            return CourseResolutionResult.noMatch("Campaign name is null or blank");
        }

        List<Course> activeCourses = loadActiveCourses();
        if (activeCourses.isEmpty()) {
            log.warn("Course resolution skipped: No active courses exist in Course Master");
            return CourseResolutionResult.noMatch("No active courses in Course Master");
        }

        DynamicCourseIndex index = buildDynamicIndex(activeCourses);
        List<Course> candidates = extractTextCourseCandidates(campaignName, index, true);
        if (candidates.isEmpty()) {
            return CourseResolutionResult.noMatch("No active course matched campaign name: " + campaignName);
        }
        if (candidates.size() == 1) {
            Course c = candidates.get(0);
            return CourseResolutionResult.success(c, "Matched course " + c.getCourseName() + " in campaign " + campaignName);
        }

        List<String> names = candidates.stream().map(Course::getCourseName).collect(Collectors.toList());
        return CourseResolutionResult.ambiguous("Ambiguous match: multiple courses detected " + names);
    }

    /**
     * Extracts course candidates from a Meta campaign name (backward-compatible helper).
     */
    public List<Course> extractCampaignCourseCandidates(String campaignName, List<Course> activeCourses) {
        if (campaignName == null || campaignName.trim().isBlank() || activeCourses == null || activeCourses.isEmpty()) {
            return Collections.emptyList();
        }
        DynamicCourseIndex index = buildDynamicIndex(activeCourses);
        return extractTextCourseCandidates(campaignName, index, true);
    }

    /**
     * Extracts course candidates from an Ad Name.
     */
    public List<Course> extractAdCourseCandidates(String adName, List<Course> activeCourses) {
        if (adName == null || adName.trim().isBlank() || activeCourses == null || activeCourses.isEmpty()) {
            return Collections.emptyList();
        }
        DynamicCourseIndex index = buildDynamicIndex(activeCourses);
        return extractTextCourseCandidates(adName, index, false);
    }

    /**
     * Matches an applicant's form answer string against active courses (returns null if unmatched or ambiguous).
     */
    public Course matchCourseAnswer(String answer, List<Course> activeCourses) {
        if (answer == null || answer.trim().isBlank() || activeCourses == null || activeCourses.isEmpty()) {
            return null;
        }
        DynamicCourseIndex index = buildDynamicIndex(activeCourses);
        TextResolutionOutcome outcome = resolveFormAnswerValues(List.of(answer.trim()), index);
        return outcome.status == OutcomeStatus.UNIQUE_MATCH ? outcome.course : null;
    }

    /**
     * Cleans campaign prefixes (e.g. RU_LG_, RU_BA_) and date/marketing suffixes.
     */
    public String cleanCampaignName(String campaignName) {
        if (campaignName == null) return "";
        String s = campaignName.trim();

        // 1. Remove prefixes like RU_LG_, RU_BA_, RU_, LG_, BA_ (case-insensitive)
        s = s.replaceAll("^(?i)(ru[_\\s-]+(lg|ba)[_\\s-]+|ru[_\\s-]+|lg[_\\s-]+|ba[_\\s-]+)", "");

        // 2. Remove trailing date suffixes: e.g. _12-11-26, _21-10-2026, 14 NOV, 14-NOV, 12-10-2026
        s = s.replaceAll("(?i)([_\\s]+\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4})$", "");
        s = s.replaceAll("(?i)([_\\s]+\\d{1,2}\\s+[a-z]{3,9})$", "");
        s = s.replaceAll("(?i)([_\\s]+\\d{1,2}[-_][a-z]{3,9})$", "");

        // 3. Remove common marketing suffixes: e.g. "Admission 2027", "Admissions Campaign", "Lead Generation"
        s = s.replaceAll("(?i)([_\\s-]+(admissions?|lead[_\\s-]+generation|campaign))(\\s+\\d{4})?", "");

        return s.trim();
    }

    /**
     * Extracts the course-selection question and applicant's selected answer(s) from Meta field_data.
     */
    public FormCourseAnswer extractFormCourseAnswer(List<MetaLeadFieldDataDTO> fieldData) {
        if (fieldData == null || fieldData.isEmpty()) {
            return null;
        }

        // 1. First pass: explicit normalized course-interest question phrases
        for (MetaLeadFieldDataDTO f : fieldData) {
            if (f == null || f.getName() == null) continue;
            String normalizedQ = normalizeQuestionName(f.getName());
            for (String pattern : COURSE_QUESTION_KEYWORDS) {
                if (normalizedQ.equals(pattern) || normalizedQ.contains(pattern)) {
                    List<String> vals = f.getAllValues();
                    if (!vals.isEmpty()) {
                        return new FormCourseAnswer(f.getName(), String.join(", ", vals), vals);
                    }
                }
            }
        }

        // 2. Second pass: generic fallback for questions containing "course" or "program"
        for (MetaLeadFieldDataDTO f : fieldData) {
            if (f == null || f.getName() == null) continue;
            String normalizedQ = normalizeQuestionName(f.getName());
            if ((normalizedQ.contains("course") || normalizedQ.contains("program"))
                    && !normalizedQ.contains("course type")
                    && !normalizedQ.contains("course fee")
                    && !normalizedQ.contains("course duration")
                    && !normalizedQ.contains("program code")) {
                List<String> vals = f.getAllValues();
                if (!vals.isEmpty()) {
                    return new FormCourseAnswer(f.getName(), String.join(", ", vals), vals);
                }
            }
        }

        return null;
    }

    // =========================================================================
    // Dynamic Course Index & Matching Engine (Zero Hardcoding)
    // =========================================================================

    private List<Course> loadActiveCourses() {
        List<Course> raw = courseRepository.findByStatusAndIsDeletedFalseOrderByCourseNameAsc(Status.ACTIVE);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        return raw.stream()
                .filter(Objects::nonNull)
                .filter(c -> !c.isDeleted() && c.isActive())
                .collect(Collectors.toList());
    }

    private DynamicCourseIndex buildDynamicIndex(List<Course> activeCourses) {
        Map<UUID, List<String>> aliasesByCourseId = new HashMap<>();
        if (courseAliasRepository != null) {
            List<CourseAlias> dbAliases = courseAliasRepository.findAllActiveAliases();
            if (dbAliases != null) {
                for (CourseAlias alias : dbAliases) {
                    if (alias != null && alias.isActive() && !alias.isDeleted()
                            && alias.getCourse() != null && alias.getCourse().getId() != null
                            && alias.getAliasName() != null && !alias.getAliasName().isBlank()) {
                        aliasesByCourseId
                                .computeIfAbsent(alias.getCourse().getId(), k -> new ArrayList<>())
                                .add(alias.getAliasName().trim());
                    }
                }
            }
        }

        List<CourseEntry> entries = new ArrayList<>(activeCourses.size());
        Map<String, Set<Course>> exactNameIndex = new HashMap<>();
        Map<String, Set<Course>> exactCodeIndex = new HashMap<>();
        Map<String, Set<Course>> exactAliasIndex = new HashMap<>();
        Map<String, Set<Course>> compactIndex = new HashMap<>();
        Map<String, Set<Course>> acronymIndex = new HashMap<>();

        for (Course course : activeCourses) {
            String rawName = safeTrim(course.getCourseName());
            String rawCode = safeTrim(course.getCourseCode());
            List<String> dbAliases = aliasesByCourseId.getOrDefault(course.getId(), Collections.emptyList());

            Set<String> allForms = new LinkedHashSet<>();

            if (!rawName.isEmpty()) {
                String normName = normalizeTextWithDotCollapse(rawName);
                String normSpaced = normalizeTextSpaced(rawName);
                String compact = normalizeCompact(rawName);
                indexKey(exactNameIndex, normName, course);
                indexKey(exactNameIndex, normSpaced, course);
                indexKey(compactIndex, compact, course);
                allForms.add(normName);
                allForms.add(normSpaced);

                String acronym = extractSignificantAcronym(rawName);
                if (acronym != null) {
                    indexKey(acronymIndex, acronym, course);
                    allForms.add(acronym);
                }
            }

            if (!rawCode.isEmpty()) {
                String normCode = normalizeTextWithDotCollapse(rawCode);
                String normCodeSpaced = normalizeTextSpaced(rawCode);
                String compactCode = normalizeCompact(rawCode);
                indexKey(exactCodeIndex, normCode, course);
                indexKey(exactCodeIndex, normCodeSpaced, course);
                indexKey(compactIndex, compactCode, course);
                allForms.add(normCode);
                allForms.add(normCodeSpaced);
            }

            for (String alias : dbAliases) {
                String normAlias = normalizeTextWithDotCollapse(alias);
                String normAliasSpaced = normalizeTextSpaced(alias);
                String compactAlias = normalizeCompact(alias);
                indexKey(exactAliasIndex, normAlias, course);
                indexKey(exactAliasIndex, normAliasSpaced, course);
                indexKey(compactIndex, compactAlias, course);
                allForms.add(normAlias);
                allForms.add(normAliasSpaced);
            }

            List<List<String>> significantTokenVariants = new ArrayList<>();
            if (!rawName.isEmpty()) {
                List<String> t = extractSignificantTokens(rawName, false);
                if (!t.isEmpty()) significantTokenVariants.add(t);
            }
            if (!rawCode.isEmpty()) {
                List<String> t = extractSignificantTokens(rawCode, false);
                if (!t.isEmpty()) significantTokenVariants.add(t);
            }
            for (String alias : dbAliases) {
                List<String> t = extractSignificantTokens(alias, false);
                if (!t.isEmpty()) significantTokenVariants.add(t);
            }

            entries.add(new CourseEntry(course, allForms, significantTokenVariants));
        }

        return new DynamicCourseIndex(entries, exactNameIndex, exactCodeIndex, exactAliasIndex, compactIndex, acronymIndex);
    }

    private void indexKey(Map<String, Set<Course>> index, String key, Course course) {
        if (key != null && !key.isBlank()) {
            index.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(course);
        }
    }

    private TextResolutionOutcome resolveFormAnswerValues(List<String> rawValues, DynamicCourseIndex index) {
        if (rawValues == null || rawValues.isEmpty()) {
            return TextResolutionOutcome.noMatch();
        }

        if (rawValues.size() == 1) {
            TextResolutionOutcome direct = resolveSingleFormAnswer(rawValues.get(0), index);
            if (direct.status != OutcomeStatus.NO_MATCH) {
                return direct;
            }
            // Check if a single string contains delimited multi-selections like "BMLT, DMLT" or "BMLT / DMLT"
            String raw = rawValues.get(0);
            if (raw != null && raw.matches(".*[/,|;\\n].*|(?i).*\\s+(and|&)\\s+.*")) {
                String[] parts = raw.split("(?i)[/,|;\\n]|\\s+(?:and|&)\\s+");
                if (parts.length > 1) {
                    return resolveMultipleParts(Arrays.asList(parts), index);
                }
            }
            return direct;
        }

        return resolveMultipleParts(rawValues, index);
    }

    private TextResolutionOutcome resolveMultipleParts(List<String> parts, DynamicCourseIndex index) {
        Set<Course> matchedCourses = new LinkedHashSet<>();
        MetaCourseResolutionResult.Confidence bestConf = MetaCourseResolutionResult.Confidence.MEDIUM;
        boolean anyAmbiguous = false;

        for (String part : parts) {
            if (part == null || part.isBlank()) continue;
            TextResolutionOutcome outcome = resolveSingleFormAnswer(part.trim(), index);
            if (outcome.status == OutcomeStatus.UNIQUE_MATCH && outcome.course != null) {
                matchedCourses.add(outcome.course);
                if (outcome.confidence == MetaCourseResolutionResult.Confidence.HIGH) {
                    bestConf = MetaCourseResolutionResult.Confidence.HIGH;
                }
            } else if (outcome.status == OutcomeStatus.AMBIGUOUS) {
                anyAmbiguous = true;
                matchedCourses.addAll(outcome.candidates);
            }
        }

        if (anyAmbiguous || matchedCourses.size() > 1) {
            return TextResolutionOutcome.ambiguous(new ArrayList<>(matchedCourses));
        }
        if (matchedCourses.size() == 1) {
            long nonBlankCount = parts.stream().filter(p -> p != null && !p.isBlank()).count();
            if (nonBlankCount > 1) {
                Set<String> normalizedDistinct = parts.stream()
                        .filter(p -> p != null && !p.isBlank())
                        .map(this::normalizeCompact)
                        .collect(Collectors.toSet());
                if (normalizedDistinct.size() > 1) {
                    return TextResolutionOutcome.noMatch();
                }
            }
            return TextResolutionOutcome.unique(matchedCourses.iterator().next(), bestConf);
        }
        return TextResolutionOutcome.noMatch();
    }

    private TextResolutionOutcome resolveSingleFormAnswer(String answer, DynamicCourseIndex index) {
        if (answer == null || answer.isBlank()) {
            return TextResolutionOutcome.noMatch();
        }
        String trimmed = answer.trim();
        String normCollapsed = normalizeTextWithDotCollapse(trimmed);
        String normSpaced = normalizeTextSpaced(trimmed);
        String compact = normalizeCompact(trimmed);

        // 1. Exact Course Name match
        TextResolutionOutcome exactName = checkIndex(index.exactNameIndex, normCollapsed, normSpaced, MetaCourseResolutionResult.Confidence.HIGH);
        if (exactName != null) return exactName;

        // 2. Exact Course Code match
        TextResolutionOutcome exactCode = checkIndex(index.exactCodeIndex, normCollapsed, normSpaced, MetaCourseResolutionResult.Confidence.HIGH);
        if (exactCode != null) return exactCode;

        // 3. Exact DB Course Alias match
        TextResolutionOutcome exactAlias = checkIndex(index.exactAliasIndex, normCollapsed, normSpaced, MetaCourseResolutionResult.Confidence.HIGH);
        if (exactAlias != null) return exactAlias;

        // 4. Compact alphanumeric match (e.g., "BTech" vs "B.Tech", "MSC_FOOD" vs "MScFood")
        TextResolutionOutcome compactMatch = checkIndex(index.compactIndex, compact, compact, MetaCourseResolutionResult.Confidence.HIGH);
        if (compactMatch != null) return compactMatch;

        // 5. Dynamic significant-word acronym match (both directions: answer->acronym and acronym->course)
        Set<Course> acronymMatches = new LinkedHashSet<>();
        if (index.acronymIndex.containsKey(compact)) {
            acronymMatches.addAll(index.acronymIndex.get(compact));
        }
        String answerAcronym = extractSignificantAcronym(trimmed);
        if (answerAcronym != null) {
            if (index.exactCodeIndex.containsKey(answerAcronym)) {
                acronymMatches.addAll(index.exactCodeIndex.get(answerAcronym));
            }
            if (index.exactNameIndex.containsKey(answerAcronym)) {
                acronymMatches.addAll(index.exactNameIndex.get(answerAcronym));
            }
            if (index.compactIndex.containsKey(answerAcronym)) {
                acronymMatches.addAll(index.compactIndex.get(answerAcronym));
            }
        }
        if (acronymMatches.size() == 1) {
            return TextResolutionOutcome.unique(acronymMatches.iterator().next(), MetaCourseResolutionResult.Confidence.HIGH);
        } else if (acronymMatches.size() > 1) {
            return TextResolutionOutcome.ambiguous(new ArrayList<>(acronymMatches));
        }

        // 6. Discrete token-boundary & abbreviated multi-token match
        List<Course> candidates = extractTextCourseCandidates(trimmed, index, false);
        if (candidates.size() == 1) {
            return TextResolutionOutcome.unique(candidates.get(0), MetaCourseResolutionResult.Confidence.MEDIUM);
        } else if (candidates.size() > 1) {
            return TextResolutionOutcome.ambiguous(candidates);
        }

        return TextResolutionOutcome.noMatch();
    }

    private TextResolutionOutcome checkIndex(
            Map<String, Set<Course>> index,
            String key1,
            String key2,
            MetaCourseResolutionResult.Confidence confidence) {
        Set<Course> hits = new LinkedHashSet<>();
        if (key1 != null && !key1.isEmpty() && index.containsKey(key1)) {
            hits.addAll(index.get(key1));
        }
        if (key2 != null && !key2.isEmpty() && index.containsKey(key2)) {
            hits.addAll(index.get(key2));
        }
        if (hits.size() == 1) {
            return TextResolutionOutcome.unique(hits.iterator().next(), confidence);
        } else if (hits.size() > 1) {
            return TextResolutionOutcome.ambiguous(new ArrayList<>(hits));
        }
        return null;
    }

    /**
     * Extracts unambiguous course candidates from free-form Ad or Campaign text using:
     * 1. Explicit multi-course segment splitting ('/', ',', '|', ';')
     * 2. Exact segment matching & discrete token-boundary matching
     * 3. Multi-token prefix/degree abbreviation matching (e.g., "MA Psy" -> "MA Psychology", "M Design" -> "Master of Design")
     * 4. Subsumption resolution (more specific course wins over generic parent)
     */
    private List<Course> extractTextCourseCandidates(String rawText, DynamicCourseIndex index, boolean isCampaign) {
        if (rawText == null || rawText.trim().isBlank()) {
            return Collections.emptyList();
        }

        String cleaned = isCampaign ? cleanCampaignName(rawText) : cleanAdName(rawText);
        Map<Course, MatchScore> matched = new LinkedHashMap<>();

        if (cleaned.matches(".*[/,|;].*")) {
            String[] segments = cleaned.split("[/,|;]");
            for (String seg : segments) {
                String trimmedSeg = seg.trim();
                if (trimmedSeg.isEmpty()) continue;
                evaluateSegmentCandidates(trimmedSeg, index, matched);
            }
        }

        evaluateSegmentCandidates(cleaned, index, matched);
        if (!cleaned.equalsIgnoreCase(rawText.trim())) {
            evaluateTextBoundaryOnly(rawText, index, matched);
        }

        if (matched.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Course> filtered = resolveSubsumptionAndExactness(matched);
        List<Course> ordered = new ArrayList<>(filtered);
        ordered.sort(Comparator.comparing(Course::getCourseName, Comparator.nullsLast(String::compareToIgnoreCase)));
        return ordered;
    }

    private void evaluateSegmentCandidates(String segment, DynamicCourseIndex index, Map<Course, MatchScore> matched) {
        if (segment == null || segment.isBlank()) return;

        String normSeg = normalizeTextWithDotCollapse(segment);
        String compactSeg = normalizeCompact(segment);

        boolean exactFound = false;
        for (CourseEntry entry : index.entries) {
            if (entry.normalizedForms.contains(normSeg) || entry.normalizedForms.contains(compactSeg)) {
                recordScore(matched, entry.course, new MatchScore(entry.course, normSeg, normSeg.length() + 100, true));
                exactFound = true;
            }
        }
        if (exactFound) {
            return;
        }

        if (index.acronymIndex.containsKey(compactSeg)) {
            for (Course c : index.acronymIndex.get(compactSeg)) {
                recordScore(matched, c, new MatchScore(c, compactSeg, compactSeg.length() + 80, true));
                exactFound = true;
            }
            if (exactFound) {
                return;
            }
        }

        // Check reverse acronym: segment phrase's significant-word initials matching a short course code/name (e.g. "Master of Business Administration" -> "MBA")
        String segAcronym = extractSignificantAcronym(segment);
        if (segAcronym != null) {
            Set<Course> revHits = new LinkedHashSet<>();
            if (index.exactCodeIndex.containsKey(segAcronym)) revHits.addAll(index.exactCodeIndex.get(segAcronym));
            if (index.exactNameIndex.containsKey(segAcronym)) revHits.addAll(index.exactNameIndex.get(segAcronym));
            if (index.compactIndex.containsKey(segAcronym)) revHits.addAll(index.compactIndex.get(segAcronym));
            if (revHits.size() == 1) {
                Course c = revHits.iterator().next();
                recordScore(matched, c, new MatchScore(c, segAcronym, normSeg.length() + 80, true));
                return;
            }
        }

        evaluateTextBoundaryOnly(segment, index, matched);

        List<String> queryTokens = extractSignificantTokens(segment, true);
        if (queryTokens.size() >= 2) {
            for (CourseEntry entry : index.entries) {
                for (List<String> courseTokens : entry.tokenVariants) {
                    if (matchesTokenAbbreviation(queryTokens, courseTokens)) {
                        String joined = String.join(" ", queryTokens);
                        recordScore(matched, entry.course, new MatchScore(entry.course, joined, joined.length() + queryTokens.size() * 10, false));
                    }
                }
            }
        }
    }

    private void evaluateTextBoundaryOnly(String targetText, DynamicCourseIndex index, Map<Course, MatchScore> matched) {
        if (targetText == null || targetText.isBlank()) return;

        String normalizedTarget = normalizeTextWithDotCollapse(targetText);
        String spacedTarget = normalizeTextSpaced(targetText);

        for (CourseEntry entry : index.entries) {
            String bestTerm = null;
            int bestLen = -1;
            boolean exactMatch = false;

            for (String form : entry.normalizedForms) {
                if (form == null || form.isBlank() || form.length() < 2) continue;

                if (form.equals(normalizedTarget) || form.equals(spacedTarget)) {
                    int score = form.length() + 100 + (form.equals(normalizedTarget) ? 5 : 0);
                    if (score > bestLen) {
                        bestLen = score;
                        bestTerm = form;
                        exactMatch = true;
                    }
                } else if (containsDiscreteTokenPhrase(normalizedTarget, form)) {
                    int score = form.length() + 5;
                    if (score > bestLen) {
                        bestLen = score;
                        bestTerm = form;
                    }
                } else if (containsDiscreteTokenPhrase(spacedTarget, form)) {
                    int score = form.length();
                    if (score > bestLen) {
                        bestLen = score;
                        bestTerm = form;
                    }
                }
            }

            if (bestTerm != null) {
                recordScore(matched, entry.course, new MatchScore(entry.course, bestTerm, bestLen, exactMatch));
            }
        }
    }

    private void recordScore(Map<Course, MatchScore> matched, Course course, MatchScore candidate) {
        MatchScore existing = matched.get(course);
        if (existing == null || candidate.score > existing.score || (candidate.exact && !existing.exact)) {
            matched.put(course, candidate);
        }
    }

    private Set<Course> resolveSubsumptionAndExactness(Map<Course, MatchScore> candidates) {
        Set<Course> result = new LinkedHashSet<>(candidates.keySet());
        if (result.size() <= 1) {
            return result;
        }

        List<Course> exactCandidates = candidates.values().stream()
                .filter(ms -> ms.exact)
                .map(ms -> ms.course)
                .toList();
        if (exactCandidates.size() == 1) {
            MatchScore exactScore = candidates.get(exactCandidates.get(0));
            String exactCompact = normalizeCompact(exactScore.matchedTerm);
            boolean allOthersContainedInExact = candidates.values().stream()
                    .filter(ms -> !ms.course.equals(exactScore.course))
                    .allMatch(ms -> exactScore.matchedTerm.contains(ms.matchedTerm)
                            || exactCompact.contains(normalizeCompact(ms.matchedTerm)));
            if (allOthersContainedInExact) {
                return new LinkedHashSet<>(exactCandidates);
            }
        }

        for (Course c1 : candidates.keySet()) {
            MatchScore m1 = candidates.get(c1);
            String m1Compact = normalizeCompact(m1.matchedTerm);
            for (Course c2 : candidates.keySet()) {
                if (c1.equals(c2)) continue;
                MatchScore m2 = candidates.get(c2);
                if (m2.matchedTerm.length() > m1.matchedTerm.length()
                        && (containsDiscreteTokenPhrase(m2.matchedTerm, m1.matchedTerm)
                                || (m1Compact.length() >= 2 && containsDiscreteTokenPhrase(m2.matchedTerm, m1Compact)))) {
                    result.remove(c1);
                }
            }
        }
        return result;
    }

    private boolean matchesTokenAbbreviation(List<String> queryTokens, List<String> courseTokens) {
        if (queryTokens.isEmpty() || courseTokens.isEmpty() || queryTokens.size() > courseTokens.size()) {
            return false;
        }

        if (!tokensCompatible(queryTokens.get(0), courseTokens.get(0), true)) {
            return false;
        }

        int qi = 1;
        int ci = 1;
        while (qi < queryTokens.size() && ci < courseTokens.size()) {
            String qt = queryTokens.get(qi);
            String ct = courseTokens.get(ci);

            if (tokensCompatible(qt, ct, false)) {
                qi++;
                ci++;
                continue;
            }

            if (qi == queryTokens.size() - 1 && qt.length() >= 2 && courseTokens.size() - ci >= 2) {
                StringBuilder initials = new StringBuilder();
                for (int k = ci; k < courseTokens.size(); k++) {
                    if (!courseTokens.get(k).isEmpty()) {
                        initials.append(courseTokens.get(k).charAt(0));
                    }
                }
                if (initials.toString().equals(qt)) {
                    return true;
                }
            }

            ci++;
        }

        return qi == queryTokens.size();
    }

    private boolean tokensCompatible(String queryTok, String courseTok, boolean isFirstToken) {
        if (queryTok.equals(courseTok)) {
            return true;
        }
        if (isFirstToken) {
            if ("b".equals(queryTok) && (courseTok.equals("bachelor") || courseTok.equals("bachelors"))) return true;
            if ("m".equals(queryTok) && (courseTok.equals("master") || courseTok.equals("masters"))) return true;
            if ("d".equals(queryTok) && courseTok.equals("diploma")) return true;
            return false;
        }
        if (queryTok.length() >= 3 && courseTok.startsWith(queryTok)) {
            return true;
        }
        return false;
    }

    private List<String> extractSignificantTokens(String text, boolean stripMarketingNoise) {
        String norm = normalizeTextWithDotCollapse(text);
        if (norm.isEmpty()) return Collections.emptyList();
        String[] parts = norm.split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String p : parts) {
            if (p.isEmpty() || STOP_WORDS.contains(p)) continue;
            if (stripMarketingNoise && MARKETING_NOISE_TOKENS.contains(p)) continue;
            if (stripMarketingNoise && p.matches("^20\\d{2}$")) continue;
            tokens.add(p);
        }
        return tokens;
    }

    private String cleanAdName(String adName) {
        if (adName == null) return "";
        String s = adName.trim();
        s = s.replaceAll("^(?i)(ru[_\\s-]+(lg|ba)[_\\s-]+|ru[_\\s-]+)", "");
        s = s.replaceAll("(?i)\\b(admissions?|lead[_\\s-]+generation|campaign|apply\\s+now|20\\d{2})\\b", " ");
        return s.replaceAll("\\s+", " ").trim();
    }

    private String extractSignificantAcronym(String phrase) {
        if (phrase == null || phrase.isBlank()) return null;
        String norm = normalizeTextSpaced(phrase);
        String[] words = norm.split("\\s+");
        StringBuilder sb = new StringBuilder();
        int sigCount = 0;
        for (String w : words) {
            if (w.isEmpty() || STOP_WORDS.contains(w) || MARKETING_NOISE_TOKENS.contains(w) || w.matches("^20\\d{2}$")) {
                continue;
            }
            sb.append(w.charAt(0));
            sigCount++;
        }
        return sigCount >= 3 ? sb.toString() : null;
    }

    private boolean containsDiscreteTokenPhrase(String normalizedTarget, String normalizedPhrase) {
        if (normalizedTarget == null || normalizedPhrase == null || normalizedPhrase.isEmpty()) {
            return false;
        }
        String regex = "(?<=^|\\s)" + Pattern.quote(normalizedPhrase) + "(?=$|\\s)";
        return Pattern.compile(regex).matcher(normalizedTarget).find();
    }

    private List<String> detectConflicts(Course formCourse, List<Course> adCandidates, List<Course> campaignCandidates) {
        List<String> conflicts = new ArrayList<>();
        if (adCandidates.size() == 1 && !adCandidates.get(0).getId().equals(formCourse.getId())) {
            conflicts.add("Ad indicated '" + adCandidates.get(0).getCourseName() + "'");
        }
        if (campaignCandidates.size() == 1 && !campaignCandidates.get(0).getId().equals(formCourse.getId())) {
            conflicts.add("Campaign indicated '" + campaignCandidates.get(0).getCourseName() + "'");
        }
        return conflicts;
    }

    private String normalizeTextWithDotCollapse(String input) {
        if (input == null) return "";
        String n = Normalizer.normalize(input, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim();
        n = n.replaceAll("(?<=\\p{Alpha})\\.(?=\\p{Alpha})", "");
        n = n.replaceAll("[^a-z0-9\\s]", " ");
        return n.replaceAll("\\s+", " ").trim();
    }

    private String normalizeTextSpaced(String input) {
        if (input == null) return "";
        String n = Normalizer.normalize(input, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .trim();
        n = n.replaceAll("[^a-z0-9\\s]", " ");
        return n.replaceAll("\\s+", " ").trim();
    }

    private String normalizeCompact(String input) {
        if (input == null) return "";
        return Normalizer.normalize(input, Normalizer.Form.NFKC)
                .replaceAll("[^a-zA-Z0-9]", "")
                .toLowerCase(Locale.ROOT);
    }

    private String normalizeQuestionName(String name) {
        if (name == null) return "";
        return name.toLowerCase(Locale.ROOT)
                .replace('_', ' ')
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String safeTrim(String val) {
        return val != null ? val.trim() : "";
    }

    private enum OutcomeStatus {
        UNIQUE_MATCH, AMBIGUOUS, NO_MATCH
    }

    private static class TextResolutionOutcome {
        final OutcomeStatus status;
        final Course course;
        final MetaCourseResolutionResult.Confidence confidence;
        final List<Course> candidates;

        private TextResolutionOutcome(OutcomeStatus status, Course course, MetaCourseResolutionResult.Confidence confidence, List<Course> candidates) {
            this.status = status;
            this.course = course;
            this.confidence = confidence;
            this.candidates = candidates;
        }

        static TextResolutionOutcome unique(Course c, MetaCourseResolutionResult.Confidence conf) {
            return new TextResolutionOutcome(OutcomeStatus.UNIQUE_MATCH, c, conf, List.of(c));
        }

        static TextResolutionOutcome ambiguous(List<Course> candidates) {
            return new TextResolutionOutcome(OutcomeStatus.AMBIGUOUS, null, MetaCourseResolutionResult.Confidence.NONE, candidates);
        }

        static TextResolutionOutcome noMatch() {
            return new TextResolutionOutcome(OutcomeStatus.NO_MATCH, null, MetaCourseResolutionResult.Confidence.NONE, Collections.emptyList());
        }
    }

    private static class DynamicCourseIndex {
        final List<CourseEntry> entries;
        final Map<String, Set<Course>> exactNameIndex;
        final Map<String, Set<Course>> exactCodeIndex;
        final Map<String, Set<Course>> exactAliasIndex;
        final Map<String, Set<Course>> compactIndex;
        final Map<String, Set<Course>> acronymIndex;

        DynamicCourseIndex(
                List<CourseEntry> entries,
                Map<String, Set<Course>> exactNameIndex,
                Map<String, Set<Course>> exactCodeIndex,
                Map<String, Set<Course>> exactAliasIndex,
                Map<String, Set<Course>> compactIndex,
                Map<String, Set<Course>> acronymIndex) {
            this.entries = entries;
            this.exactNameIndex = exactNameIndex;
            this.exactCodeIndex = exactCodeIndex;
            this.exactAliasIndex = exactAliasIndex;
            this.compactIndex = compactIndex;
            this.acronymIndex = acronymIndex;
        }
    }

    private static class CourseEntry {
        final Course course;
        final Set<String> normalizedForms;
        final List<List<String>> tokenVariants;

        CourseEntry(Course course, Set<String> normalizedForms, List<List<String>> tokenVariants) {
            this.course = course;
            this.normalizedForms = normalizedForms;
            this.tokenVariants = tokenVariants;
        }
    }

    private static class MatchScore {
        final Course course;
        final String matchedTerm;
        final int score;
        final boolean exact;

        MatchScore(Course course, String matchedTerm, int score, boolean exact) {
            this.course = course;
            this.matchedTerm = matchedTerm;
            this.score = score;
            this.exact = exact;
        }
    }

    @Getter
    @AllArgsConstructor
    public static class FormCourseAnswer {
        private final String questionName;
        private final String rawAnswer;
        private final List<String> values;

        public FormCourseAnswer(String questionName, String rawAnswer) {
            this(questionName, rawAnswer, rawAnswer != null ? List.of(rawAnswer) : Collections.emptyList());
        }
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class MetaCourseResolutionResult {

        public enum ResolutionMethod {
            FORM_ANSWER,
            AD_NAME,
            CAMPAIGN_NAME,
            MANUAL,
            UNRESOLVED
        }

        public enum Confidence {
            HIGH,
            MEDIUM,
            LOW,
            NONE
        }

        public enum Status {
            SUCCESS,
            NO_MATCH,
            AMBIGUOUS,
            MULTI_COURSE_MISSING_ANSWER,
            CONFLICT
        }

        private final Status status;
        private final Course course;
        private final ResolutionMethod mappingMethod;
        private final Confidence confidence;
        private final String mappingReason;
        private final String courseQuestion;
        private final String courseAnswer;
        private final List<Course> campaignCandidates;
        private final List<Course> adCandidates;
        private final boolean multiCourseCampaign;

        public boolean isSuccess() {
            return course != null && (status == Status.SUCCESS || status == Status.CONFLICT);
        }

        public static MetaCourseResolutionResult success(
                Course course,
                ResolutionMethod method,
                Confidence confidence,
                String reason,
                String question,
                String answer,
                List<Course> campaignCandidates,
                List<Course> adCandidates,
                boolean multiCourse) {
            return MetaCourseResolutionResult.builder()
                    .status(Status.SUCCESS)
                    .course(course)
                    .mappingMethod(method)
                    .confidence(confidence)
                    .mappingReason(reason)
                    .courseQuestion(question)
                    .courseAnswer(answer)
                    .campaignCandidates(campaignCandidates)
                    .adCandidates(adCandidates)
                    .multiCourseCampaign(multiCourse)
                    .build();
        }

        public static MetaCourseResolutionResult success(
                Course course,
                ResolutionMethod method,
                String reason,
                String question,
                String answer,
                List<Course> candidates,
                boolean multiCourse) {
            return success(course, method, Confidence.HIGH, reason, question, answer, candidates, Collections.emptyList(), multiCourse);
        }

        public static MetaCourseResolutionResult conflict(
                Course course,
                ResolutionMethod method,
                Confidence confidence,
                String reason,
                String question,
                String answer,
                List<Course> campaignCandidates,
                List<Course> adCandidates,
                boolean multiCourse) {
            return MetaCourseResolutionResult.builder()
                    .status(Status.CONFLICT)
                    .course(course)
                    .mappingMethod(method)
                    .confidence(confidence)
                    .mappingReason(reason)
                    .courseQuestion(question)
                    .courseAnswer(answer)
                    .campaignCandidates(campaignCandidates)
                    .adCandidates(adCandidates)
                    .multiCourseCampaign(multiCourse)
                    .build();
        }

        public static MetaCourseResolutionResult multiCourseMissingAnswer(
                String reason,
                String question,
                String answer,
                List<Course> campaignCandidates,
                List<Course> adCandidates) {
            return MetaCourseResolutionResult.builder()
                    .status(Status.MULTI_COURSE_MISSING_ANSWER)
                    .course(null)
                    .mappingMethod(ResolutionMethod.UNRESOLVED)
                    .confidence(Confidence.NONE)
                    .mappingReason(reason)
                    .courseQuestion(question)
                    .courseAnswer(answer)
                    .campaignCandidates(campaignCandidates)
                    .adCandidates(adCandidates)
                    .multiCourseCampaign(true)
                    .build();
        }

        public static MetaCourseResolutionResult ambiguous(
                String reason,
                String question,
                String answer,
                List<Course> campaignCandidates,
                List<Course> adCandidates,
                boolean multiCourse) {
            return MetaCourseResolutionResult.builder()
                    .status(Status.AMBIGUOUS)
                    .course(null)
                    .mappingMethod(ResolutionMethod.UNRESOLVED)
                    .confidence(Confidence.NONE)
                    .mappingReason(reason)
                    .courseQuestion(question)
                    .courseAnswer(answer)
                    .campaignCandidates(campaignCandidates)
                    .adCandidates(adCandidates)
                    .multiCourseCampaign(multiCourse)
                    .build();
        }

        public static MetaCourseResolutionResult noMatch(
                String reason,
                String question,
                String answer,
                List<Course> candidates,
                boolean multiCourse) {
            return noMatch(reason, question, answer, candidates, Collections.emptyList(), multiCourse);
        }

        public static MetaCourseResolutionResult noMatch(
                String reason,
                String question,
                String answer,
                List<Course> campaignCandidates,
                List<Course> adCandidates,
                boolean multiCourse) {
            return MetaCourseResolutionResult.builder()
                    .status(Status.NO_MATCH)
                    .course(null)
                    .mappingMethod(ResolutionMethod.UNRESOLVED)
                    .confidence(Confidence.NONE)
                    .mappingReason(reason)
                    .courseQuestion(question)
                    .courseAnswer(answer)
                    .campaignCandidates(campaignCandidates)
                    .adCandidates(adCandidates)
                    .multiCourseCampaign(multiCourse)
                    .build();
        }
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class CourseResolutionResult {

        public enum Status {
            SUCCESS,
            NO_MATCH,
            AMBIGUOUS
        }

        private final Status status;
        private final Course course;
        private final String matchReason;

        public boolean isSuccess() {
            return status == Status.SUCCESS && course != null;
        }

        public boolean isAmbiguous() {
            return status == Status.AMBIGUOUS;
        }

        public static CourseResolutionResult success(Course course, String reason) {
            return CourseResolutionResult.builder()
                    .status(Status.SUCCESS)
                    .course(course)
                    .matchReason(reason)
                    .build();
        }

        public static CourseResolutionResult noMatch(String reason) {
            return CourseResolutionResult.builder()
                    .status(Status.NO_MATCH)
                    .course(null)
                    .matchReason(reason)
                    .build();
        }

        public static CourseResolutionResult ambiguous(String reason) {
            return CourseResolutionResult.builder()
                    .status(Status.AMBIGUOUS)
                    .course(null)
                    .matchReason(reason)
                    .build();
        }
    }
}
