package com.app.datadistribution.service.impl;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.dto.whatsapp.CoursePosterDTO;
import com.app.datadistribution.dto.whatsapp.CoursePosterMetadataRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppResolvedTemplateDTO;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareRequest;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareResponse;
import com.app.datadistribution.dto.whatsapp.PreparedCourseWhatsAppMessageDTO;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptLogResponse;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptRecordRequest;
import com.app.datadistribution.dto.whatsapp.WhatsAppMessageTypeOptionDTO;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseCommunicationConfig;
import com.app.datadistribution.entity.CourseImage;
import com.app.datadistribution.entity.CourseInfoPanel;
import com.app.datadistribution.entity.CourseWhatsAppMessage;
import com.app.datadistribution.entity.Lead;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.StudentWhatsAppMessageLog;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.enums.RegistrationStatus;
import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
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
import com.app.datadistribution.service.interfaces.ICourseWhatsAppService;
import com.app.datadistribution.service.interfaces.ICrmConfigService;
import com.app.datadistribution.service.interfaces.ILeadDataScopeService;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CourseWhatsAppServiceImpl implements ICourseWhatsAppService {

    private static final String DEFAULT_INFO_SESSION = "2026-27";
    private static final String DEFAULT_COUNTRY_CODE = "91";
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*\\}\\}");

    private final CourseWhatsAppMessageRepository messageRepository;
    private final StudentWhatsAppMessageLogRepository logRepository;
    private final CourseRepository courseRepository;
    private final ProgramRepository programRepository;
    private final CourseInfoPanelRepository infoPanelRepository;
    private final CourseCommunicationConfigRepository configRepository;
    private final CourseImageRepository courseImageRepository;
    private final FileStorageService fileStorageService;
    private final LeadRepository leadRepository;
    private final UserRepository userRepository;
    private final ICrmConfigService crmConfigService;
    private final ILeadDataScopeService leadDataScopeService;

    @Override
    @Transactional(readOnly = true)
    public List<WhatsAppMessageTypeOptionDTO> getMessageTypes() {
        return Arrays.stream(WhatsAppMessageType.values())
                .map(type -> WhatsAppMessageTypeOptionDTO.builder()
                        .code(type.name())
                        .displayName(type.getDisplayName())
                        .description(type.getDescription())
                        .registrationFormLinkPreferred(type.isRegistrationFormLinkPreferred())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CourseWhatsAppMessageResponse> getMessages(
            UUID courseId,
            UUID programId,
            WhatsAppMessageType messageType,
            WhatsAppTemplateScope scope,
            Boolean enabled,
            String search,
            Pageable pageable) {

        Specification<CourseWhatsAppMessage> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (scope != null) {
                predicates.add(cb.equal(root.get("templateScope"), scope));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (programId != null) {
                Join<CourseWhatsAppMessage, Course> courseJoin = root.join("course", JoinType.LEFT);
                Join<Course, Program> coursePrograms = courseJoin.join("programs", JoinType.LEFT);
                query.distinct(true);
                predicates.add(cb.or(
                        cb.equal(root.get("program").get("id"), programId),
                        cb.equal(coursePrograms.get("id"), programId)
                ));
            }
            if (messageType != null) {
                predicates.add(cb.equal(root.get("messageType"), messageType));
            }
            if (enabled != null) {
                predicates.add(cb.equal(root.get("enabled"), enabled));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                Join<CourseWhatsAppMessage, Course> courseJoin = root.join("course", JoinType.LEFT);
                Join<CourseWhatsAppMessage, Program> programJoin = root.join("program", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(courseJoin.get("courseName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(courseJoin.get("courseCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(programJoin.get("name"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("title"), "")), pattern),
                        cb.like(cb.lower(root.get("messageBody")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return messageRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CourseWhatsAppMessageResponse getMessageById(UUID id) {
        CourseWhatsAppMessage entity = messageRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Course WhatsApp message not found with id: " + id));
        return toResponse(entity);
    }

    @Override
    @Transactional
    public CourseWhatsAppMessageResponse createMessage(CourseWhatsAppMessageRequest request) throws BadRequestException {
        WhatsAppTemplateScope scope = resolveRequestedScope(request, null);
        validateTemplatePlaceholdersSyntax(request.getMessageBody());

        if (scope == WhatsAppTemplateScope.GLOBAL) {
            enforceGlobalTemplateManageAccess();
            Optional<CourseWhatsAppMessage> existingGlobalOpt =
                    messageRepository.findByTemplateScopeAndMessageType(WhatsAppTemplateScope.GLOBAL, request.getMessageType());
            if (existingGlobalOpt.isPresent() && !existingGlobalOpt.get().isDeleted()) {
                throw new BadRequestException("A Global " + request.getMessageType().getDisplayName()
                        + " WhatsApp template already exists. Edit the existing global template instead.");
            }

            CourseWhatsAppMessage entity = existingGlobalOpt.orElseGet(CourseWhatsAppMessage::new);
            entity.setDeleted(false);
            entity.setTemplateScope(WhatsAppTemplateScope.GLOBAL);
            entity.setScopeKey(CourseWhatsAppMessage.GLOBAL_SCOPE_KEY);
            entity.setCourse(null);
            entity.setProgram(null);
            entity.setMessageType(request.getMessageType());
            entity.setTitle(trimToNull(request.getTitle()));
            entity.setMessageBody(request.getMessageBody().trim());
            entity.setEnabled(request.getEnabled() == null || request.getEnabled());
            entity.setNotes(trimToNull(request.getNotes()));

            CourseWhatsAppMessage saved = messageRepository.save(entity);
            log.info("Global WhatsApp template saved: type={}, id={}", saved.getMessageType(), saved.getId());
            return toResponse(saved);
        }

        if (request.getCourseId() == null) {
            throw new BadRequestException("Course is required for a course-specific template.");
        }
        Course course = resolveCourse(request.getCourseId());
        Program program = resolveOptionalProgramForCourse(request.getProgramId(), course);

        Optional<CourseWhatsAppMessage> existingOpt =
                messageRepository.findByCourseIdAndMessageType(course.getId(), request.getMessageType());
        if (existingOpt.isPresent() && !existingOpt.get().isDeleted()) {
            throw new BadRequestException("A " + request.getMessageType().getDisplayName()
                    + " WhatsApp message already exists for course '" + course.getCourseName() + "'.");
        }

        CourseWhatsAppMessage entity = existingOpt.orElseGet(CourseWhatsAppMessage::new);
        entity.setDeleted(false);
        entity.setTemplateScope(WhatsAppTemplateScope.COURSE);
        entity.setScopeKey(course.getId().toString().toLowerCase(Locale.ROOT));
        entity.setCourse(course);
        entity.setProgram(program);
        entity.setMessageType(request.getMessageType());
        entity.setTitle(trimToNull(request.getTitle()));
        entity.setMessageBody(request.getMessageBody().trim());
        entity.setEnabled(request.getEnabled() == null || request.getEnabled());
        entity.setNotes(trimToNull(request.getNotes()));

        CourseWhatsAppMessage saved = messageRepository.save(entity);
        log.info("Course WhatsApp message saved: course={}, type={}, id={}",
                course.getCourseName(), saved.getMessageType(), saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public CourseWhatsAppMessageResponse updateMessage(UUID id, CourseWhatsAppMessageRequest request) throws BadRequestException {
        CourseWhatsAppMessage entity = messageRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Course WhatsApp message not found with id: " + id));

        WhatsAppTemplateScope existingScope = effectiveScope(entity);
        WhatsAppTemplateScope targetScope = resolveRequestedScope(request, existingScope);

        if (existingScope == WhatsAppTemplateScope.GLOBAL || targetScope == WhatsAppTemplateScope.GLOBAL) {
            enforceGlobalTemplateManageAccess();
        }

        validateTemplatePlaceholdersSyntax(request.getMessageBody());

        if (targetScope == WhatsAppTemplateScope.GLOBAL) {
            if (existingScope != WhatsAppTemplateScope.GLOBAL || entity.getMessageType() != request.getMessageType()) {
                Optional<CourseWhatsAppMessage> conflict =
                        messageRepository.findByTemplateScopeAndMessageTypeAndIsDeletedFalse(
                                WhatsAppTemplateScope.GLOBAL, request.getMessageType());
                if (conflict.isPresent() && !conflict.get().getId().equals(id)) {
                    throw new BadRequestException("Another Global " + request.getMessageType().getDisplayName()
                            + " WhatsApp template already exists.");
                }
            }
            entity.setTemplateScope(WhatsAppTemplateScope.GLOBAL);
            entity.setScopeKey(CourseWhatsAppMessage.GLOBAL_SCOPE_KEY);
            entity.setCourse(null);
            entity.setProgram(null);
        } else {
            if (request.getCourseId() == null) {
                throw new BadRequestException("Course is required for a course-specific template.");
            }
            Course course = resolveCourse(request.getCourseId());
            Program program = resolveOptionalProgramForCourse(request.getProgramId(), course);

            boolean changedCourse = entity.getCourse() == null || !entity.getCourse().getId().equals(course.getId());
            if (existingScope != WhatsAppTemplateScope.COURSE || changedCourse || entity.getMessageType() != request.getMessageType()) {
                Optional<CourseWhatsAppMessage> conflict =
                        messageRepository.findByCourseIdAndMessageTypeAndIsDeletedFalse(course.getId(), request.getMessageType());
                if (conflict.isPresent() && !conflict.get().getId().equals(id)) {
                    throw new BadRequestException("Another " + request.getMessageType().getDisplayName()
                            + " WhatsApp message already exists for course '" + course.getCourseName() + "'.");
                }
            }
            entity.setTemplateScope(WhatsAppTemplateScope.COURSE);
            entity.setScopeKey(course.getId().toString().toLowerCase(Locale.ROOT));
            entity.setCourse(course);
            entity.setProgram(program);
        }

        entity.setMessageType(request.getMessageType());
        entity.setTitle(trimToNull(request.getTitle()));
        entity.setMessageBody(request.getMessageBody().trim());
        if (request.getEnabled() != null) {
            entity.setEnabled(request.getEnabled());
        }
        entity.setNotes(trimToNull(request.getNotes()));

        CourseWhatsAppMessage saved = messageRepository.save(entity);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public CourseWhatsAppMessageResponse toggleEnabled(UUID id, boolean enabled) {
        CourseWhatsAppMessage entity = messageRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Course WhatsApp message not found with id: " + id));
        if (effectiveScope(entity) == WhatsAppTemplateScope.GLOBAL) {
            enforceGlobalTemplateManageAccess();
        }
        entity.setEnabled(enabled);
        return toResponse(messageRepository.save(entity));
    }

    @Override
    @Transactional
    public void deleteMessage(UUID id) {
        CourseWhatsAppMessage entity = messageRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Course WhatsApp message not found with id: " + id));
        if (effectiveScope(entity) == WhatsAppTemplateScope.GLOBAL) {
            enforceGlobalTemplateManageAccess();
        }
        entity.setDeleted(true);
        entity.setEnabled(false);
        messageRepository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public CourseWhatsAppResolvedTemplateDTO resolveTemplateForCourse(UUID courseId, WhatsAppMessageType messageType) {
        Course course = resolveCourse(courseId);
        List<CoursePosterDTO> posters = getCoursePosters(courseId, true);
        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);

        Optional<CourseWhatsAppMessage> courseTemplateOpt =
                messageRepository.findByCourseIdAndMessageTypeAndIsDeletedFalse(courseId, messageType);
        Optional<CourseWhatsAppMessage> globalTemplateOpt =
                messageRepository.findByTemplateScopeAndMessageTypeAndIsDeletedFalse(WhatsAppTemplateScope.GLOBAL, messageType);

        TemplateResolution resolution = resolveTemplateWithPrecedence(
                course,
                messageType,
                courseTemplateOpt.orElse(null),
                globalTemplateOpt.orElse(null)
        );

        CourseWhatsAppMessage effective = resolution.effectiveTemplate;
        if (effective == null) {
            return CourseWhatsAppResolvedTemplateDTO.builder()
                    .found(false)
                    .enabled(false)
                    .courseId(course.getId())
                    .courseName(course.getCourseName())
                    .courseCode(course.getCourseCode())
                    .messageType(messageType)
                    .messageTypeDisplay(messageType != null ? messageType.getDisplayName() : null)
                    .warning(resolution.errorMessage)
                    .defaultPosterImageId(defaultPoster != null ? defaultPoster.getId() : null)
                    .availablePosters(posters)
                    .build();
        }

        WhatsAppTemplateScope scope = effectiveScope(effective);
        return CourseWhatsAppResolvedTemplateDTO.builder()
                .found(true)
                .enabled(effective.isEnabled())
                .courseId(course.getId())
                .courseName(course.getCourseName())
                .courseCode(course.getCourseCode())
                .messageType(messageType)
                .messageTypeDisplay(messageType.getDisplayName())
                .templateId(effective.getId())
                .templateScope(scope)
                .templateScopeDisplay(scope.getDisplayName())
                .title(effective.getTitle())
                .messageBody(effective.getMessageBody())
                .resolutionSource(scope.name())
                .defaultPosterImageId(defaultPoster != null ? defaultPoster.getId() : null)
                .availablePosters(posters)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public CourseWhatsAppPreviewResponse previewTemplate(CourseWhatsAppPreviewRequest request)
            throws BadRequestException, UnauthorizedException {
        if (request == null || request.getMessageBody() == null || request.getMessageBody().isBlank()) {
            throw new BadRequestException("Message body is required for preview.");
        }

        Course course = request.getCourseId() != null ? resolveCourse(request.getCourseId()) : null;
        Program program = (request.getProgramId() != null && course != null)
                ? resolveOptionalProgramForCourse(request.getProgramId(), course)
                : (request.getProgramId() != null
                        ? programRepository.findById(request.getProgramId()).filter(p -> !p.isDeleted()).orElse(null)
                        : null);
        Lead lead = request.getLeadId() != null
                ? leadRepository.findById(request.getLeadId())
                        .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + request.getLeadId()))
                : null;
        if (lead != null) {
            leadDataScopeService.validateLeadReadAccess(lead, leadDataScopeService.getCurrentUserScope());
        }

        Map<String, String> values = buildResolvedVariableMap(lead, course, program, lead == null);
        RenderResult renderResult = renderStrict(request.getMessageBody(), values);

        return CourseWhatsAppPreviewResponse.builder()
                .renderedMessage(renderResult.renderedText)
                .valid(renderResult.errors.isEmpty())
                .validationErrors(renderResult.errors)
                .resolvedVariables(values)
                .build();
    }

    @Override
    @Transactional
    public MultiCourseWhatsAppPrepareResponse prepareMultiCourseMessages(
            UUID leadId,
            MultiCourseWhatsAppPrepareRequest request) throws BadRequestException, UnauthorizedException {

        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));
        leadDataScopeService.validateLeadReadAccess(lead, leadDataScopeService.getCurrentUserScope());

        if (request == null || request.getCourseIds() == null || request.getCourseIds().isEmpty()) {
            throw new BadRequestException("At least one course must be selected.");
        }
        if (request.getMessageType() == null) {
            throw new BadRequestException("Message type is required.");
        }

        User initiatingUser = resolveCurrentUser();
        User assignedCounselor = lead.getAssignedTo();
        String counselorDisplayName = resolveUserDisplayName(assignedCounselor);
        boolean registeredStudent = isLeadRegistered(lead);

        String targetDigits;
        boolean alternateUsed = request.isUseAlternateNumber();
        if (alternateUsed) {
            targetDigits = normalizePhoneDigits(request.getAlternatePhoneNumber(), request.getAlternateCountryCode(), true);
        } else {
            targetDigits = normalizePhoneDigits(lead.getPhoneNumber(), DEFAULT_COUNTRY_CODE, false);
        }
        String maskedTargetPhone = maskPhone(targetDigits);

        // Preserve selection order without duplicates
        List<UUID> orderedCourseIds = new ArrayList<>(new LinkedHashSet<>(request.getCourseIds()));
        Map<UUID, Course> courseMap = courseRepository.findAllById(orderedCourseIds).stream()
                .filter(c -> !c.isDeleted())
                .collect(Collectors.toMap(Course::getId, c -> c));

        Map<UUID, CourseWhatsAppMessage> courseTemplateMap = messageRepository
                .findByCourseIdsAndMessageTypeAndIsDeletedFalse(orderedCourseIds, request.getMessageType())
                .stream()
                .filter(m -> m.getCourse() != null && effectiveScope(m) == WhatsAppTemplateScope.COURSE)
                .collect(Collectors.toMap(m -> m.getCourse().getId(), m -> m, (a, b) -> a));

        CourseWhatsAppMessage globalTemplate = messageRepository
                .findByTemplateScopeAndMessageTypeAndIsDeletedFalse(WhatsAppTemplateScope.GLOBAL, request.getMessageType())
                .orElse(null);

        Map<UUID, UUID> requestedPosterByCourse = request.getSelectedPosterIds() != null
                ? request.getSelectedPosterIds()
                : Map.of();
        Set<UUID> skipPosterCourseIds = request.getSkipPosterCourseIds() != null
                ? request.getSkipPosterCourseIds()
                : Set.of();

        Optional<String> registrationUrlOpt = crmConfigService.getRegistrationFormUrl();
        String journeyWarning = buildJourneyWarning(registeredStudent, request.getMessageType());

        List<PreparedCourseWhatsAppMessageDTO> items = new ArrayList<>();
        for (UUID courseId : orderedCourseIds) {
            Course course = courseMap.get(courseId);
            if (course == null) {
                items.add(PreparedCourseWhatsAppMessageDTO.builder()
                        .courseId(courseId)
                        .messageType(request.getMessageType())
                        .messageTypeDisplay(request.getMessageType().getDisplayName())
                        .valid(false)
                        .validationError("Selected course was not found or is inactive.")
                        .build());
                continue;
            }

            CourseInfoPanel infoPanel = resolveActiveInfoPanel(course.getId());
            String feesDisplay = resolveCourseFeesDisplay(course, infoPanel);
            String durationDisplay = resolveCourseDurationDisplay(course, infoPanel);

            TemplateResolution resolution = resolveTemplateWithPrecedence(
                    course,
                    request.getMessageType(),
                    courseTemplateMap.get(courseId),
                    globalTemplate
            );
            CourseWhatsAppMessage template = resolution.effectiveTemplate;
            WhatsAppTemplateScope resolvedScope = template != null ? effectiveScope(template) : null;
            Program preferredProgram = (template != null && resolvedScope == WhatsAppTemplateScope.COURSE)
                    ? template.getProgram()
                    : null;
            String programDisplay = resolveProgramDisplay(lead, course, preferredProgram);

            PosterResolution posterResolution = resolvePosterSelectionForCourse(
                    course,
                    requestedPosterByCourse.get(courseId),
                    skipPosterCourseIds.contains(courseId)
            );
            CourseImage poster = posterResolution.selectedPoster;
            boolean hasPoster = poster != null && fileStorageService.exists(poster.getImageUrl());
            String posterEndpoint = hasPoster ? buildPosterFileEndpoint(course.getId(), poster.getId()) : null;
            String posterWarning = posterResolution.posterWarning;

            if (template == null) {
                String errorMsg = resolution.errorMessage;
                StudentWhatsAppMessageLog failedLog = saveAuditLog(
                        lead, course, resolution.candidateTemplate, hasPoster ? poster.getId() : null, request.getMessageType(),
                        initiatingUser, assignedCounselor,
                        maskedTargetPhone, alternateUsed, WhatsAppAttemptStatus.FAILED_VALIDATION, false, null, errorMsg);
                items.add(PreparedCourseWhatsAppMessageDTO.builder()
                        .logId(failedLog.getId())
                        .courseId(course.getId())
                        .courseName(course.getCourseName())
                        .courseCode(course.getCourseCode())
                        .programName(programDisplay)
                        .courseFees(feesDisplay)
                        .courseDuration(durationDisplay)
                        .messageType(request.getMessageType())
                        .messageTypeDisplay(request.getMessageType().getDisplayName())
                        .templateId(resolution.candidateTemplate != null ? resolution.candidateTemplate.getId() : null)
                        .templateScope(resolution.candidateTemplate != null ? effectiveScope(resolution.candidateTemplate) : null)
                        .templateScopeDisplay(resolution.candidateTemplate != null ? effectiveScope(resolution.candidateTemplate).getDisplayName() : null)
                        .templateTitle(resolution.candidateTemplate != null ? resolution.candidateTemplate.getTitle() : null)
                        .alternateNumberUsed(alternateUsed)
                        .academicCounselorName(counselorDisplayName)
                        .hasPoster(hasPoster)
                        .posterImageId(hasPoster ? poster.getId() : null)
                        .defaultPosterImageId(posterResolution.defaultPosterId)
                        .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                        .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                        .posterFileEndpoint(posterEndpoint)
                        .posterWarning(posterWarning)
                        .availablePosters(posterResolution.availablePosters)
                        .valid(false)
                        .validationError(errorMsg)
                        .build());
                continue;
            }

            Map<String, String> variables = buildResolvedVariableMap(lead, course, preferredProgram, false);
            RenderResult renderResult = renderStrict(template.getMessageBody(), variables);
            String itemWarning = null;

            if (targetDigits == null && renderResult.errors.isEmpty()) {
                renderResult.errors.add("Student does not have a valid phone number on record. Enter an alternate WhatsApp number to continue.");
            }
            if (registeredStudent
                    && request.getMessageType() == WhatsAppMessageType.REGISTRATION_FORM_MESSAGE) {
                itemWarning = "Student is already marked registered; confirm before sharing a registration form link.";
            }

            if (!renderResult.errors.isEmpty()) {
                String combinedError = String.join(" ", renderResult.errors);
                StudentWhatsAppMessageLog failedLog = saveAuditLog(
                        lead, course, template, hasPoster ? poster.getId() : null, request.getMessageType(),
                        initiatingUser, assignedCounselor,
                        maskedTargetPhone, alternateUsed, WhatsAppAttemptStatus.FAILED_VALIDATION, false, null, combinedError);
                items.add(PreparedCourseWhatsAppMessageDTO.builder()
                        .logId(failedLog.getId())
                        .courseId(course.getId())
                        .courseName(course.getCourseName())
                        .courseCode(course.getCourseCode())
                        .programName(programDisplay)
                        .courseFees(feesDisplay)
                        .courseDuration(durationDisplay)
                        .messageType(request.getMessageType())
                        .messageTypeDisplay(request.getMessageType().getDisplayName())
                        .templateId(template.getId())
                        .templateScope(resolvedScope)
                        .templateScopeDisplay(resolvedScope.getDisplayName())
                        .templateTitle(template.getTitle())
                        .templateResolutionSource(resolvedScope.name())
                        .renderedMessage(renderResult.renderedText)
                        .recipientPhoneMasked(maskedTargetPhone)
                        .alternateNumberUsed(alternateUsed)
                        .academicCounselorName(counselorDisplayName)
                        .registrationFormLink(registrationUrlOpt.orElse(null))
                        .hasPoster(hasPoster)
                        .posterImageId(hasPoster ? poster.getId() : null)
                        .defaultPosterImageId(posterResolution.defaultPosterId)
                        .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                        .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                        .posterFileEndpoint(posterEndpoint)
                        .posterWarning(posterWarning)
                        .availablePosters(posterResolution.availablePosters)
                        .valid(false)
                        .validationError(combinedError)
                        .warning(itemWarning)
                        .build());
                continue;
            }

            String encodedMessage = URLEncoder.encode(renderResult.renderedText, StandardCharsets.UTF_8)
                    .replace("+", "%20");
            // Open directly in WhatsApp Web chat on desktop browsers without triggering the api.whatsapp.com landing screen
            String whatsAppWebUrl = "https://web.whatsapp.com/send?phone=" + targetDigits + "&text=" + encodedMessage;
            String whatsAppMobileUrl = "https://wa.me/" + targetDigits + "?text=" + encodedMessage;
            String whatsAppAppUrl = "whatsapp://send?phone=" + targetDigits + "&text=" + encodedMessage;

            StudentWhatsAppMessageLog preparedLog = saveAuditLog(
                    lead,
                    course,
                    template,
                    hasPoster ? poster.getId() : null,
                    request.getMessageType(),
                    initiatingUser,
                    assignedCounselor,
                    maskedTargetPhone,
                    alternateUsed,
                    WhatsAppAttemptStatus.MESSAGE_PREPARED,
                    false,
                    null,
                    alternateUsed
                            ? "Prepared WhatsApp redirection using alternate number (primary number untouched)."
                            : "Prepared personalized WhatsApp redirection.");

            items.add(PreparedCourseWhatsAppMessageDTO.builder()
                    .logId(preparedLog.getId())
                    .courseId(course.getId())
                    .courseName(course.getCourseName())
                    .courseCode(course.getCourseCode())
                    .programName(programDisplay)
                    .courseFees(feesDisplay)
                    .courseDuration(durationDisplay)
                    .messageType(request.getMessageType())
                    .messageTypeDisplay(request.getMessageType().getDisplayName())
                    .templateId(template.getId())
                    .templateScope(resolvedScope)
                    .templateScopeDisplay(resolvedScope.getDisplayName())
                    .templateTitle(template.getTitle())
                    .templateResolutionSource(resolvedScope.name())
                    .renderedMessage(renderResult.renderedText)
                    .whatsAppUrl(whatsAppWebUrl)
                    .whatsAppMobileUrl(whatsAppMobileUrl)
                    .whatsAppAppUrl(whatsAppAppUrl)
                    .recipientPhoneMasked(maskedTargetPhone)
                    .alternateNumberUsed(alternateUsed)
                    .academicCounselorName(counselorDisplayName)
                    .registrationFormLink(registrationUrlOpt.orElse(null))
                    .hasPoster(hasPoster)
                    .posterImageId(hasPoster ? poster.getId() : null)
                    .defaultPosterImageId(posterResolution.defaultPosterId)
                    .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                    .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                    .posterFileEndpoint(posterEndpoint)
                    .posterWarning(posterWarning)
                    .availablePosters(posterResolution.availablePosters)
                    .valid(true)
                    .warning(itemWarning)
                    .build());
        }

        return MultiCourseWhatsAppPrepareResponse.builder()
                .leadId(lead.getId())
                .leadCode(lead.getLeadCode())
                .studentName(lead.getFullName())
                .primaryPhoneMasked(maskPhone(normalizePhoneDigits(lead.getPhoneNumber(), DEFAULT_COUNTRY_CODE, false)))
                .alternatePhoneMasked(maskPhone(normalizePhoneDigits(lead.getAlternatePhoneNumber(), DEFAULT_COUNTRY_CODE, false)))
                .registeredStudent(registeredStudent)
                .registrationStatus(lead.getRegistrationStatus() != null ? lead.getRegistrationStatus().name() : null)
                .leadStatusCode(lead.getCurrentStatus() != null ? lead.getCurrentStatus().getCode() : null)
                .assignedCounselorName(counselorDisplayName)
                .messageType(request.getMessageType())
                .messageTypeDisplay(request.getMessageType().getDisplayName())
                .journeyWarning(journeyWarning)
                .items(items)
                .build();
    }

    @Override
    @Transactional
    public WhatsAppAttemptLogResponse recordAttempt(UUID leadId, WhatsAppAttemptRecordRequest request)
            throws BadRequestException, UnauthorizedException {

        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));
        leadDataScopeService.validateLeadReadAccess(lead, leadDataScopeService.getCurrentUserScope());

        if (request == null || request.getActionStatus() == null || request.getMessageType() == null) {
            throw new BadRequestException("Message type and action status are required.");
        }

        User initiatingUser = resolveCurrentUser();
        User assignedCounselor = lead.getAssignedTo();
        Course course = request.getCourseId() != null ? courseRepository.findById(request.getCourseId()).orElse(null) : null;
        CourseWhatsAppMessage template = request.getTemplateId() != null
                ? messageRepository.findByIdAndIsDeletedFalse(request.getTemplateId()).orElse(null)
                : null;

        String maskedPhone;
        if (request.isAlternateNumberUsed()) {
            String digits = normalizePhoneDigits(request.getAlternatePhoneNumber(), request.getAlternateCountryCode(), true);
            maskedPhone = maskPhone(digits);
        } else {
            maskedPhone = maskPhone(normalizePhoneDigits(lead.getPhoneNumber(), DEFAULT_COUNTRY_CODE, false));
        }

        boolean opened = request.getActionStatus() == WhatsAppAttemptStatus.WHATSAPP_OPENED
                || request.getActionStatus() == WhatsAppAttemptStatus.ALTERNATE_NUMBER_USED;

        StudentWhatsAppMessageLog logEntity = null;
        if (request.getLogId() != null) {
            logEntity = logRepository.findById(request.getLogId())
                    .filter(l -> l.getLead() != null && l.getLead().getId().equals(leadId))
                    .orElse(null);
        }

        if (logEntity == null) {
            logEntity = StudentWhatsAppMessageLog.builder()
                    .lead(lead)
                    .course(course)
                    .courseWhatsAppMessage(template)
                    .messageType(request.getMessageType())
                    .initiatingUserId(initiatingUser != null ? initiatingUser.getId() : null)
                    .initiatingUserName(resolveUserDisplayName(initiatingUser))
                    .assignedCounselorId(assignedCounselor != null ? assignedCounselor.getId() : null)
                    .assignedCounselorName(resolveUserDisplayName(assignedCounselor))
                    .recipientPhoneMasked(maskedPhone)
                    .alternateNumberUsed(request.isAlternateNumberUsed())
                    .resultStatus(request.getActionStatus())
                    .whatsAppOpened(opened)
                    .openedAt(opened ? LocalDateTime.now() : null)
                    .posterImageId(request.getPosterImageId())
                    .details(trimToNull(request.getDetails()))
                    .build();
        } else {
            if (maskedPhone != null) {
                logEntity.setRecipientPhoneMasked(maskedPhone);
            }
            if (request.getPosterImageId() != null) {
                logEntity.setPosterImageId(request.getPosterImageId());
            }
            logEntity.setAlternateNumberUsed(request.isAlternateNumberUsed() || logEntity.isAlternateNumberUsed());
            logEntity.setResultStatus(request.getActionStatus());
            if (opened) {
                logEntity.setWhatsAppOpened(true);
                logEntity.setOpenedAt(LocalDateTime.now());
            }
            if (request.getDetails() != null && !request.getDetails().isBlank()) {
                logEntity.setDetails(request.getDetails().trim());
            }
        }

        return toLogResponse(logRepository.save(logEntity));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WhatsAppAttemptLogResponse> getLeadHistory(UUID leadId, Pageable pageable)
            throws BadRequestException, UnauthorizedException {
        Lead lead = leadRepository.findById(leadId)
                .orElseThrow(() -> new ResourcesNotFoundException("Lead not found with id: " + leadId));
        leadDataScopeService.validateLeadReadAccess(lead, leadDataScopeService.getCurrentUserScope());
        return logRepository.findByLeadIdAndIsDeletedFalseOrderByCreatedAtDesc(leadId, pageable)
                .map(this::toLogResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public CoursePosterDTO getCoursePoster(UUID courseId) {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolveCoursePosterImage(courseId);
        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        return toPosterDto(course, poster, defaultPoster != null ? defaultPoster.getId() : null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CoursePosterDTO> getCoursePosters(UUID courseId, boolean activeOnly) {
        Course course = resolveCourse(courseId);
        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        UUID defaultId = defaultPoster != null ? defaultPoster.getId() : null;
        List<CourseImage> images = loadCourseImagesForGallery(courseId, activeOnly);

        List<CoursePosterDTO> result = new ArrayList<>();
        Set<UUID> seenIds = new LinkedHashSet<>();
        for (CourseImage img : images) {
            if (img == null || img.isDeleted() || !seenIds.add(img.getId())) continue;
            if (activeOnly && (!img.isActive() || !fileStorageService.exists(img.getImageUrl()))) {
                continue;
            }
            result.add(toPosterDto(course, img, defaultId));
        }
        if (defaultPoster != null && !seenIds.contains(defaultPoster.getId()) && !defaultPoster.isDeleted()) {
            if (!activeOnly || (defaultPoster.isActive() && fileStorageService.exists(defaultPoster.getImageUrl()))) {
                result.add(0, toPosterDto(course, defaultPoster, defaultId));
            }
        }
        return result;
    }

    @Override
    @Transactional
    public CoursePosterDTO uploadOrReplaceCoursePoster(UUID courseId, MultipartFile file, String displayName)
            throws BadRequestException {
        Course course = resolveCourse(courseId);
        String storedUrl = fileStorageService.storeFile(file, "courses/" + courseId + "/posters");

        CourseCommunicationConfig config = configRepository.findByCourseIdAndIsDeletedFalse(courseId)
                .orElseGet(() -> CourseCommunicationConfig.builder().course(course).build());

        CourseImage previousPoster = config.getWhatsappImage();
        String effectiveName = hasText(displayName)
                ? displayName.trim()
                : (hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : course.getCourseName() + " Poster");

        CourseImage newPoster = courseImageRepository.save(CourseImage.builder()
                .course(course)
                .imageUrl(storedUrl)
                .storageKey(storedUrl)
                .displayName(effectiveName)
                .mimeType(trimToNull(file.getContentType()))
                .fileSize(file.getSize())
                .displayOrder(0)
                .active(true)
                .build());

        config.setWhatsappImage(newPoster);
        configRepository.save(config);

        cleanupPosterIfUnreferenced(config, previousPoster);
        log.info("Uploaded/replaced WhatsApp poster {} for course {}", newPoster.getId(), course.getCourseName());
        return toPosterDto(course, newPoster, newPoster.getId());
    }

    @Override
    @Transactional
    public List<CoursePosterDTO> uploadCoursePosters(
            UUID courseId,
            List<MultipartFile> files,
            List<String> displayNames,
            String description,
            String category) throws BadRequestException {
        Course course = resolveCourse(courseId);
        if (files == null || files.isEmpty()) {
            throw new BadRequestException("At least one poster image file is required.");
        }

        List<CourseImage> existing = loadCourseImagesForGallery(courseId, false);
        int nextOrder = existing.stream()
                .mapToInt(CourseImage::getDisplayOrder)
                .max()
                .orElse(-1) + 1;

        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        UUID defaultId = defaultPoster != null ? defaultPoster.getId() : null;

        List<CoursePosterDTO> uploaded = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            if (file == null || file.isEmpty()) {
                throw new BadRequestException("Poster file at position " + (i + 1) + " is empty.");
            }
            String storedUrl = fileStorageService.storeFile(file, "courses/" + courseId + "/posters");
            String providedName = (displayNames != null && i < displayNames.size()) ? displayNames.get(i) : null;
            String effectiveName = hasText(providedName)
                    ? providedName.trim()
                    : (hasText(file.getOriginalFilename())
                            ? stripExtension(file.getOriginalFilename())
                            : course.getCourseName() + " Poster " + (nextOrder + 1));

            CourseImage saved = courseImageRepository.save(CourseImage.builder()
                    .course(course)
                    .imageUrl(storedUrl)
                    .storageKey(storedUrl)
                    .displayName(truncate(effectiveName, 150))
                    .description(trimToNull(description))
                    .category(trimToNull(category))
                    .mimeType(trimToNull(file.getContentType()))
                    .fileSize(file.getSize())
                    .displayOrder(nextOrder++)
                    .active(true)
                    .build());

            uploaded.add(toPosterDto(course, saved, defaultId));
        }

        log.info("Uploaded {} poster(s) for course {}", uploaded.size(), course.getCourseName());
        return uploaded;
    }

    @Override
    @Transactional
    public CoursePosterDTO updateCoursePosterMetadata(
            UUID courseId,
            UUID posterId,
            CoursePosterMetadataRequest request) throws BadRequestException {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolvePosterForCourse(courseId, posterId);

        if (request != null) {
            if (request.getDisplayName() != null) {
                if (request.getDisplayName().isBlank()) {
                    throw new BadRequestException("Poster title cannot be blank.");
                }
                poster.setDisplayName(request.getDisplayName().trim());
            }
            if (request.getDescription() != null) {
                poster.setDescription(trimToNull(request.getDescription()));
            }
            if (request.getCategory() != null) {
                poster.setCategory(trimToNull(request.getCategory()));
            }
            if (request.getDisplayOrder() != null) {
                poster.setDisplayOrder(request.getDisplayOrder());
            }
            if (request.getActive() != null) {
                poster.setActive(request.getActive());
            }
        }

        CourseImage saved = courseImageRepository.save(poster);

        if (request != null && request.getIsDefault() != null) {
            if (Boolean.TRUE.equals(request.getIsDefault())) {
                CourseCommunicationConfig config = configRepository.findByCourseIdAndIsDeletedFalse(courseId)
                        .orElseGet(() -> CourseCommunicationConfig.builder().course(course).build());
                config.setWhatsappImage(saved);
                configRepository.save(config);
            } else {
                configRepository.findByCourseIdAndIsDeletedFalse(courseId).ifPresent(config -> {
                    if (config.getWhatsappImage() != null && config.getWhatsappImage().getId().equals(saved.getId())) {
                        config.setWhatsappImage(null);
                        configRepository.save(config);
                    }
                });
            }
        }

        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        return toPosterDto(course, saved, defaultPoster != null ? defaultPoster.getId() : null);
    }

    @Override
    @Transactional
    public CoursePosterDTO replaceCoursePosterFile(
            UUID courseId,
            UUID posterId,
            MultipartFile file,
            String displayName,
            String description,
            String category) throws BadRequestException {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolvePosterForCourse(courseId, posterId);
        String oldUrl = poster.getImageUrl();

        String newUrl = fileStorageService.storeFile(file, "courses/" + courseId + "/posters");
        poster.setImageUrl(newUrl);
        poster.setStorageKey(newUrl);
        poster.setMimeType(trimToNull(file.getContentType()));
        poster.setFileSize(file.getSize());
        if (hasText(displayName)) {
            poster.setDisplayName(displayName.trim());
        }
        if (description != null) {
            poster.setDescription(trimToNull(description));
        }
        if (category != null) {
            poster.setCategory(trimToNull(category));
        }

        CourseImage saved = courseImageRepository.save(poster);
        if (hasText(oldUrl) && !oldUrl.equals(newUrl)) {
            fileStorageService.deleteFile(oldUrl);
        }

        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        return toPosterDto(course, saved, defaultPoster != null ? defaultPoster.getId() : null);
    }

    @Override
    @Transactional
    public CoursePosterDTO toggleCoursePosterActive(UUID courseId, UUID posterId, boolean active) {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolvePosterForCourse(courseId, posterId);
        poster.setActive(active);
        CourseImage saved = courseImageRepository.save(poster);

        CourseImage defaultPoster = resolveConfiguredDefaultPoster(courseId);
        return toPosterDto(course, saved, defaultPoster != null ? defaultPoster.getId() : null);
    }

    @Override
    @Transactional
    public void deleteCoursePoster(UUID courseId, UUID posterId) {
        resolveCourse(courseId);
        CourseImage poster = resolvePosterForCourse(courseId, posterId);

        configRepository.findByCourseIdAndIsDeletedFalse(courseId).ifPresent(config -> {
            boolean modified = false;
            if (config.getWhatsappImage() != null && config.getWhatsappImage().getId().equals(poster.getId())) {
                config.setWhatsappImage(null);
                modified = true;
            }
            if (config.getEmailImage() != null && config.getEmailImage().getId().equals(poster.getId())) {
                config.setEmailImage(null);
                modified = true;
            }
            if (config.getInfoPanelImage() != null && config.getInfoPanelImage().getId().equals(poster.getId())) {
                config.setInfoPanelImage(null);
                modified = true;
            }
            if (modified) {
                configRepository.save(config);
            }
        });

        poster.setDeleted(true);
        poster.setActive(false);
        courseImageRepository.save(poster);
        fileStorageService.deleteFile(poster.getImageUrl());
        log.info("Deleted course poster {} for course {}", posterId, courseId);
    }

    @Override
    @Transactional
    public void removeCoursePoster(UUID courseId) {
        resolveCourse(courseId);
        CourseCommunicationConfig config = configRepository.findByCourseIdAndIsDeletedFalse(courseId)
                .orElse(null);
        if (config == null) {
            Course course = resolveCourse(courseId);
            configRepository.save(CourseCommunicationConfig.builder().course(course).whatsappImage(null).build());
            return;
        }
        CourseImage previousPoster = config.getWhatsappImage();
        config.setWhatsappImage(null);
        configRepository.save(config);
        cleanupPosterIfUnreferenced(config, previousPoster);
        log.info("Removed WhatsApp poster for course {}", courseId);
    }

    @Override
    @Transactional(readOnly = true)
    public PosterFileData getCoursePosterFile(UUID courseId) throws BadRequestException {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolveCoursePosterImage(courseId);
        if (poster == null) {
            throw new ResourcesNotFoundException("No Course Poster image is configured for course: " + course.getCourseName());
        }
        return loadPosterFileData(course, poster);
    }

    @Override
    @Transactional(readOnly = true)
    public PosterFileData getCoursePosterFile(UUID courseId, UUID posterId) throws BadRequestException {
        Course course = resolveCourse(courseId);
        CourseImage poster = resolvePosterForCourse(courseId, posterId);
        return loadPosterFileData(course, poster);
    }

    private PosterFileData loadPosterFileData(Course course, CourseImage poster) {
        byte[] bytes = fileStorageService.loadFileBytes(poster.getImageUrl());
        if (bytes == null || bytes.length == 0) {
            throw new ResourcesNotFoundException("Poster image file not found on storage for course: " + course.getCourseName());
        }
        String mediaType = hasText(poster.getMimeType())
                ? poster.getMimeType()
                : fileStorageService.detectMediaType(poster.getImageUrl());
        String fileName = extractFileName(poster.getImageUrl(), course.getCourseCode());
        return new PosterFileData(bytes, mediaType, fileName);
    }

    private CourseImage resolvePosterForCourse(UUID courseId, UUID posterId) {
        return courseImageRepository.findByIdAndCourseIdAndIsDeletedFalse(posterId, courseId)
                .orElseThrow(() -> new ResourcesNotFoundException(
                        "Course poster not found with id " + posterId + " for course " + courseId));
    }

    private CourseImage resolveConfiguredDefaultPoster(UUID courseId) {
        if (courseId == null) return null;
        Optional<CourseCommunicationConfig> configOpt = configRepository.findByCourseIdAndIsDeletedFalse(courseId);
        if (configOpt.isPresent()) {
            CourseImage configured = configOpt.get().getWhatsappImage();
            if (configured != null && !configured.isDeleted() && configured.isActive()) {
                return configured;
            }
        }
        return null;
    }

    private CourseImage resolveCoursePosterImage(UUID courseId) {
        if (courseId == null) return null;
        Optional<CourseCommunicationConfig> configOpt = configRepository.findByCourseIdAndIsDeletedFalse(courseId);
        if (configOpt.isPresent()) {
            CourseImage configured = configOpt.get().getWhatsappImage();
            if (configured != null && !configured.isDeleted() && configured.isActive()) {
                return configured;
            }
            return null;
        }
        List<CourseImage> activeImages = loadCourseImagesForGallery(courseId, true);
        return !activeImages.isEmpty() ? activeImages.get(0) : null;
    }

    private List<CourseImage> loadCourseImagesForGallery(UUID courseId, boolean activeOnly) {
        if (activeOnly) {
            List<CourseImage> ordered =
                    courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(courseId);
            if (ordered != null && !ordered.isEmpty()) {
                return ordered;
            }
            List<CourseImage> legacy =
                    courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAsc(courseId);
            return legacy != null ? legacy : List.of();
        }
        List<CourseImage> ordered =
                courseImageRepository.findByCourseIdAndIsDeletedFalseOrderByDisplayOrderAscCreatedAtAsc(courseId);
        if (ordered != null && !ordered.isEmpty()) {
            return ordered;
        }
        List<CourseImage> legacy =
                courseImageRepository.findByCourseIdAndIsDeletedFalseOrderByDisplayOrderAsc(courseId);
        return legacy != null ? legacy : List.of();
    }

    private PosterResolution resolvePosterSelectionForCourse(
            Course course,
            UUID requestedPosterId,
            boolean skipPosterRequested) throws BadRequestException {
        UUID courseId = course.getId();
        Optional<CourseCommunicationConfig> configOpt = configRepository.findByCourseIdAndIsDeletedFalse(courseId);
        CourseImage defaultPoster = null;
        if (configOpt.isPresent()) {
            CourseImage configured = configOpt.get().getWhatsappImage();
            if (configured != null && !configured.isDeleted() && configured.isActive()
                    && fileStorageService.exists(configured.getImageUrl())) {
                defaultPoster = configured;
            }
        }
        UUID defaultPosterId = defaultPoster != null ? defaultPoster.getId() : null;

        List<CourseImage> gallery = new ArrayList<>(loadCourseImagesForGallery(courseId, true));
        if (defaultPoster != null && gallery.stream().noneMatch(g -> g.getId().equals(defaultPosterId))) {
            gallery.add(0, defaultPoster);
        }

        Map<UUID, CourseImage> activeById = new LinkedHashMap<>();
        List<CoursePosterDTO> availablePosters = new ArrayList<>();
        for (CourseImage img : gallery) {
            if (img == null || img.isDeleted() || !img.isActive()) continue;
            if (!fileStorageService.exists(img.getImageUrl())) continue;
            if (activeById.putIfAbsent(img.getId(), img) == null) {
                availablePosters.add(toPosterDto(course, img, defaultPosterId));
            }
        }

        if (requestedPosterId != null) {
            CourseImage chosen = activeById.get(requestedPosterId);
            if (chosen == null) {
                CourseImage found = courseImageRepository.findByIdAndCourseIdAndIsDeletedFalse(requestedPosterId, courseId)
                        .orElseThrow(() -> new BadRequestException(
                                "Selected poster does not belong to course '" + course.getCourseName() + "' or was removed."));
                if (!found.isActive()) {
                    throw new BadRequestException("Selected poster '" + found.getDisplayName() + "' is disabled.");
                }
                if (!fileStorageService.exists(found.getImageUrl())) {
                    throw new BadRequestException("Selected poster image file is missing from storage.");
                }
                chosen = found;
                availablePosters.add(toPosterDto(course, chosen, defaultPosterId));
            }
            return new PosterResolution(chosen, defaultPosterId, availablePosters, null);
        }

        if (skipPosterRequested) {
            String warning = availablePosters.isEmpty()
                    ? "No Course Poster image is configured for " + course.getCourseName() + ". Continuing with text-only message."
                    : null;
            return new PosterResolution(null, defaultPosterId, availablePosters, warning);
        }

        if (defaultPoster != null) {
            return new PosterResolution(defaultPoster, defaultPosterId, availablePosters, null);
        }

        if (availablePosters.size() == 1 && configOpt.isEmpty()) {
            CourseImage sole = activeById.values().iterator().next();
            return new PosterResolution(sole, null, availablePosters, null);
        }

        if (availablePosters.size() > 1) {
            return new PosterResolution(
                    null,
                    null,
                    availablePosters,
                    availablePosters.size() + " posters available for " + course.getCourseName() + ". Select a poster below or send text-only.");
        }

        return new PosterResolution(
                null,
                null,
                availablePosters,
                "No Course Poster image is configured for " + course.getCourseName() + ". Continuing with text-only message.");
    }

    private void cleanupPosterIfUnreferenced(CourseCommunicationConfig config, CourseImage candidate) {
        if (candidate == null) return;
        boolean usedByEmail = config.getEmailImage() != null && config.getEmailImage().getId().equals(candidate.getId());
        boolean usedByInfo = config.getInfoPanelImage() != null && config.getInfoPanelImage().getId().equals(candidate.getId());
        if (!usedByEmail && !usedByInfo) {
            candidate.setDeleted(true);
            candidate.setActive(false);
            courseImageRepository.save(candidate);
            fileStorageService.deleteFile(candidate.getImageUrl());
        }
    }

    private CoursePosterDTO toPosterDto(Course course, CourseImage poster) {
        return toPosterDto(course, poster, null);
    }

    private CoursePosterDTO toPosterDto(Course course, CourseImage poster, UUID defaultPosterId) {
        boolean hasPoster = poster != null && fileStorageService.exists(poster.getImageUrl());
        String contentType = null;
        if (poster != null) {
            contentType = hasText(poster.getMimeType())
                    ? poster.getMimeType()
                    : (hasPoster ? fileStorageService.detectMediaType(poster.getImageUrl()) : null);
        }
        return CoursePosterDTO.builder()
                .id(poster != null ? poster.getId() : null)
                .courseId(course.getId())
                .courseName(course.getCourseName())
                .courseCode(course.getCourseCode())
                .hasPoster(hasPoster)
                .posterImageId(poster != null ? poster.getId() : null)
                .displayName(poster != null ? poster.getDisplayName() : null)
                .description(poster != null ? poster.getDescription() : null)
                .category(poster != null ? poster.getCategory() : null)
                .fileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                .contentType(contentType)
                .fileSize(poster != null ? poster.getFileSize() : null)
                .displayOrder(poster != null ? poster.getDisplayOrder() : null)
                .active(poster != null && poster.isActive())
                .isDefault(poster != null && defaultPosterId != null && poster.getId().equals(defaultPosterId))
                .imageUrl(poster != null ? poster.getImageUrl() : null)
                .posterFileEndpoint(hasPoster ? buildPosterFileEndpoint(course.getId(), poster.getId()) : null)
                .createdBy(poster != null ? poster.getCreatedBy() : null)
                .createdAt(poster != null ? poster.getCreatedAt() : null)
                .updatedBy(poster != null ? poster.getUpdatedBy() : null)
                .updatedAt(poster != null ? poster.getUpdatedAt() : null)
                .build();
    }

    private String buildPosterFileEndpoint(UUID courseId, UUID posterId) {
        if (posterId != null) {
            return "/api/whatsapp/courses/" + courseId + "/posters/" + posterId + "/file";
        }
        return "/api/whatsapp/courses/" + courseId + "/poster/file";
    }

    private String stripExtension(String filename) {
        if (!hasText(filename)) return "Poster";
        int idx = filename.lastIndexOf('.');
        return idx > 0 ? filename.substring(0, idx) : filename;
    }

    private String extractFileName(String urlOrPath, String fallbackPrefix) {
        if (hasText(urlOrPath)) {
            int idx = urlOrPath.lastIndexOf('/');
            String tail = idx >= 0 ? urlOrPath.substring(idx + 1) : urlOrPath;
            if (hasText(tail)) return tail;
        }
        return (hasText(fallbackPrefix) ? fallbackPrefix.trim() : "course") + "-poster.png";
    }

    private Map<String, String> buildResolvedVariableMap(
            Lead lead,
            Course course,
            Program preferredProgram,
            boolean useSamplePlaceholdersWhenLeadNull) {

        Map<String, String> values = new LinkedHashMap<>();

        if (lead != null) {
            if (hasText(lead.getFullName())) {
                values.put("studentName", lead.getFullName().trim());
            }
            String counselorName = resolveUserDisplayName(lead.getAssignedTo());
            if (hasText(counselorName)) {
                values.put("academicCounselorName", counselorName);
            }
        } else if (useSamplePlaceholdersWhenLeadNull) {
            values.put("studentName", "Aarav Sharma");
            values.put("academicCounselorName", "Assigned Academic Counselor");
        }

        if (course != null) {
            if (hasText(course.getCourseName())) {
                values.put("courseName", course.getCourseName().trim());
            }
            CourseInfoPanel infoPanel = resolveActiveInfoPanel(course.getId());
            String fees = resolveCourseFeesDisplay(course, infoPanel);
            if (hasText(fees)) {
                values.put("courseFees", fees);
            }
            String duration = resolveCourseDurationDisplay(course, infoPanel);
            if (hasText(duration)) {
                values.put("courseDuration", duration);
            }
            String programName = resolveProgramDisplay(lead, course, preferredProgram);
            if (hasText(programName)) {
                values.put("programName", programName);
            }
        } else if (preferredProgram != null && hasText(preferredProgram.getName())) {
            values.put("programName", preferredProgram.getName().trim());
        } else if (useSamplePlaceholdersWhenLeadNull) {
            values.put("courseName", "Selected Course");
            values.put("programName", "Selected Program");
            values.put("courseFees", "Configured Course Fees");
            values.put("courseDuration", "Configured Duration");
        }

        Optional<String> regUrl = crmConfigService.getRegistrationFormUrl();
        regUrl.ifPresent(url -> values.put("registrationFormLink", url));

        return values;
    }

    private RenderResult renderStrict(String templateBody, Map<String, String> values) {
        List<String> errors = new ArrayList<>();
        Set<String> recordedErrors = new LinkedHashSet<>();
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(templateBody);
        StringBuffer sb = new StringBuffer();

        while (matcher.find()) {
            String rawKey = matcher.group(1);
            String canonicalKey = normalizePlaceholderKey(rawKey);
            if (canonicalKey == null) {
                addUniqueError(errors, recordedErrors, "Unsupported placeholder {{" + rawKey + "}} in message template.");
                matcher.appendReplacement(sb, Matcher.quoteReplacement("{{" + rawKey + "}}"));
                continue;
            }

            String replacement = values.get(canonicalKey);
            if (!hasText(replacement)) {
                addUniqueError(errors, recordedErrors, missingValueMessage(canonicalKey));
                matcher.appendReplacement(sb, Matcher.quoteReplacement("{{" + rawKey + "}}"));
            } else {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            }
        }
        matcher.appendTail(sb);

        return new RenderResult(sb.toString(), errors);
    }

    private void validateTemplatePlaceholdersSyntax(String templateBody) throws BadRequestException {
        if (templateBody == null || templateBody.isBlank()) {
            throw new BadRequestException("Message body is required.");
        }
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(templateBody);
        while (matcher.find()) {
            String rawKey = matcher.group(1);
            if (normalizePlaceholderKey(rawKey) == null) {
                throw new BadRequestException("Unsupported placeholder {{" + rawKey + "}} in message body.");
            }
        }
    }

    private String normalizePlaceholderKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            return null;
        }
        String normalized = rawKey.trim().toLowerCase(Locale.ROOT).replace("_", "").replace(".", "");
        return switch (normalized) {
            case "studentname", "leadname", "leadfullname", "fullname", "student" -> "studentName";
            case "coursename", "course" -> "courseName";
            case "programname", "program", "courseprogram", "leadprogram" -> "programName";
            case "coursefees", "fees", "fee", "coursefee" -> "courseFees";
            case "courseduration", "duration" -> "courseDuration";
            case "academiccounselorname", "academiccounsellorname", "counselorname", "counsellorname",
                    "assignedcounselor", "assignedcounsellor", "leadassignedto", "assigneduser", "assignedusername" -> "academicCounselorName";
            case "registrationformlink", "registrationlink", "reglink", "formlink" -> "registrationFormLink";
            default -> null;
        };
    }

    private String missingValueMessage(String canonicalKey) {
        return switch (canonicalKey) {
            case "studentName" -> "Student name is missing on the lead record.";
            case "courseName" -> "Course name is missing.";
            case "programName" -> "Program name could not be resolved for the selected course.";
            case "courseFees" -> "Course fees are not configured for the selected course.";
            case "courseDuration" -> "Course duration is not configured for the selected course.";
            case "academicCounselorName" -> "No Academic Counselor (assigned user) is assigned to this lead.";
            case "registrationFormLink" -> "Registration form link is not configured in CRM Config settings.";
            default -> "Missing value for placeholder " + canonicalKey + ".";
        };
    }

    private void addUniqueError(List<String> errors, Set<String> seen, String msg) {
        if (seen.add(msg)) {
            errors.add(msg);
        }
    }

    private Course resolveCourse(UUID courseId) {
        return courseRepository.findById(courseId)
                .filter(c -> !c.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Course not found with id: " + courseId));
    }

    private Program resolveOptionalProgramForCourse(UUID programId, Course course) throws BadRequestException {
        if (programId == null) {
            return null;
        }
        Program program = programRepository.findById(programId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new ResourcesNotFoundException("Program not found with id: " + programId));
        if (course.getPrograms() != null && !course.getPrograms().isEmpty()) {
            boolean linked = course.getPrograms().stream().anyMatch(p -> p.getId().equals(program.getId()));
            if (!linked) {
                throw new BadRequestException("Course '" + course.getCourseName()
                        + "' is not mapped to Program '" + program.getName() + "'.");
            }
        }
        return program;
    }

    private CourseInfoPanel resolveActiveInfoPanel(UUID courseId) {
        return infoPanelRepository.findByCourseIdAndAcademicSessionAndIsDeletedFalse(courseId, DEFAULT_INFO_SESSION)
                .orElseGet(() -> infoPanelRepository.findFirstByCourseIdAndIsDeletedFalseOrderByCreatedAtDesc(courseId)
                        .orElse(null));
    }

    private String resolveCourseFeesDisplay(Course course, CourseInfoPanel panel) {
        if (panel != null && hasText(panel.getCourseFee())) {
            return panel.getCourseFee().trim();
        }
        if (course.getFees() != null) {
            DecimalFormat df = new DecimalFormat("#,##0.##");
            return "₹ " + df.format(course.getFees());
        }
        return null;
    }

    private String resolveCourseDurationDisplay(Course course, CourseInfoPanel panel) {
        if (panel != null && hasText(panel.getDuration())) {
            return panel.getDuration().trim();
        }
        if (course.getDuration() != null) {
            String unit = hasText(course.getDurationUnit()) ? course.getDurationUnit().trim() : "Years";
            return course.getDuration() + " " + unit;
        }
        return null;
    }

    private String resolveProgramDisplay(Lead lead, Course course, Program preferredProgram) {
        if (preferredProgram != null && !preferredProgram.isDeleted() && hasText(preferredProgram.getName())) {
            return preferredProgram.getName().trim();
        }
        if (lead != null && course != null && course.getPrograms() != null && !course.getPrograms().isEmpty()) {
            Set<UUID> courseProgramIds = course.getPrograms().stream()
                    .filter(p -> !p.isDeleted())
                    .map(Program::getId)
                    .collect(Collectors.toSet());
            if (lead.getPrograms() != null) {
                Optional<String> intersecting = lead.getPrograms().stream()
                        .filter(p -> !p.isDeleted() && courseProgramIds.contains(p.getId()))
                        .map(Program::getName)
                        .filter(this::hasText)
                        .findFirst();
                if (intersecting.isPresent()) {
                    return intersecting.get().trim();
                }
            }
            if (lead.getProgram() != null && courseProgramIds.contains(lead.getProgram().getId())
                    && hasText(lead.getProgram().getName())) {
                return lead.getProgram().getName().trim();
            }
        }
        if (course != null && course.getPrograms() != null && !course.getPrograms().isEmpty()) {
            String joined = course.getPrograms().stream()
                    .filter(p -> !p.isDeleted() && hasText(p.getName()))
                    .map(p -> p.getName().trim())
                    .sorted()
                    .collect(Collectors.joining(", "));
            if (hasText(joined)) {
                return joined;
            }
        }
        if (lead != null && lead.getProgram() != null && hasText(lead.getProgram().getName())) {
            return lead.getProgram().getName().trim();
        }
        return null;
    }

    private boolean isLeadRegistered(Lead lead) {
        if (lead.getRegistrationStatus() == RegistrationStatus.COMPLETED_MATCHED
                || lead.getRegistrationStatus() == RegistrationStatus.MANUALLY_APPROVED) {
            return true;
        }
        return lead.getCurrentStatus() != null && "REGISTERED".equalsIgnoreCase(lead.getCurrentStatus().getCode());
    }

    private String buildJourneyWarning(boolean registeredStudent, WhatsAppMessageType messageType) {
        if (registeredStudent && messageType == WhatsAppMessageType.REGISTRATION_FORM_MESSAGE) {
            return "This student is already marked registered. Prefer 'Registered Message' unless explicitly resending a form link.";
        }
        if (!registeredStudent && messageType == WhatsAppMessageType.REGISTERED_MESSAGE) {
            return "This student is not marked as registered yet. Confirm before sending a Registered Message.";
        }
        return null;
    }

    private String normalizePhoneDigits(String rawPhone, String countryCode, boolean throwOnInvalid)
            throws BadRequestException {
        if (rawPhone == null || rawPhone.isBlank()) {
            if (throwOnInvalid) {
                throw new BadRequestException("Phone number is required.");
            }
            return null;
        }
        String digits = rawPhone.replaceAll("[^0-9]", "");
        if (digits.startsWith("0") && digits.length() == 11) {
            digits = digits.substring(1);
        }
        if (digits.length() == 10) {
            String cc = hasText(countryCode) ? countryCode.replaceAll("[^0-9]", "") : DEFAULT_COUNTRY_CODE;
            if (!hasText(cc)) {
                cc = DEFAULT_COUNTRY_CODE;
            }
            digits = cc + digits;
        } else if (hasText(countryCode) && throwOnInvalid) {
            String cc = countryCode.replaceAll("[^0-9]", "");
            if (hasText(cc) && !digits.startsWith(cc) && digits.length() >= 8 && digits.length() <= 11) {
                digits = cc + digits;
            }
        }
        if (digits.length() < 10 || digits.length() > 15) {
            if (throwOnInvalid) {
                throw new BadRequestException("Please enter a valid WhatsApp phone number (10 to 15 digits).");
            }
            return null;
        }
        return digits;
    }

    private String maskPhone(String normalizedDigits) {
        if (!hasText(normalizedDigits)) {
            return null;
        }
        int len = normalizedDigits.length();
        if (len <= 4) {
            return "****";
        }
        return "*".repeat(len - 4) + normalizedDigits.substring(len - 4);
    }

    private User resolveCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return userRepository.findByUsername(auth.getName()).orElse(null);
    }

    private String resolveUserDisplayName(User user) {
        if (user == null) {
            return null;
        }
        StringBuilder full = new StringBuilder();
        if (hasText(user.getFirstName())) {
            full.append(user.getFirstName().trim());
        }
        if (hasText(user.getLastName())) {
            if (!full.isEmpty()) full.append(' ');
            full.append(user.getLastName().trim());
        }
        return !full.isEmpty() ? full.toString() : user.getUsername();
    }

    private StudentWhatsAppMessageLog saveAuditLog(
            Lead lead,
            Course course,
            CourseWhatsAppMessage template,
            UUID posterImageId,
            WhatsAppMessageType messageType,
            User initiatingUser,
            User assignedCounselor,
            String recipientPhoneMasked,
            boolean alternateNumberUsed,
            WhatsAppAttemptStatus status,
            boolean opened,
            LocalDateTime openedAt,
            String details) {
        StudentWhatsAppMessageLog entity = StudentWhatsAppMessageLog.builder()
                .lead(lead)
                .course(course)
                .courseWhatsAppMessage(template)
                .posterImageId(posterImageId)
                .messageType(messageType)
                .initiatingUserId(initiatingUser != null ? initiatingUser.getId() : null)
                .initiatingUserName(resolveUserDisplayName(initiatingUser))
                .assignedCounselorId(assignedCounselor != null ? assignedCounselor.getId() : null)
                .assignedCounselorName(resolveUserDisplayName(assignedCounselor))
                .recipientPhoneMasked(recipientPhoneMasked)
                .alternateNumberUsed(alternateNumberUsed)
                .resultStatus(status)
                .whatsAppOpened(opened)
                .openedAt(openedAt)
                .details(truncate(details, 1000))
                .build();
        return logRepository.save(entity);
    }

    private CourseWhatsAppMessageResponse toResponse(CourseWhatsAppMessage entity) {
        WhatsAppTemplateScope scope = effectiveScope(entity);
        Course course = scope == WhatsAppTemplateScope.COURSE ? entity.getCourse() : null;
        CourseInfoPanel infoPanel = course != null ? resolveActiveInfoPanel(course.getId()) : null;
        CourseImage poster = course != null ? resolveCoursePosterImage(course.getId()) : null;
        int activePosterCount = 0;
        if (course != null) {
            List<CourseImage> gallery = loadCourseImagesForGallery(course.getId(), true);
            Set<UUID> activeIds = new LinkedHashSet<>();
            for (CourseImage img : gallery) {
                if (img != null && !img.isDeleted() && img.isActive()) {
                    activeIds.add(img.getId());
                }
            }
            if (poster != null && !poster.isDeleted() && poster.isActive()) {
                activeIds.add(poster.getId());
            }
            activePosterCount = activeIds.size();
        }
        boolean hasPoster = (poster != null && fileStorageService.exists(poster.getImageUrl())) || activePosterCount > 0;
        List<String> programNames = new ArrayList<>();
        if (course != null && course.getPrograms() != null) {
            course.getPrograms().stream()
                    .filter(p -> !p.isDeleted() && hasText(p.getName()))
                    .map(p -> p.getName().trim())
                    .sorted()
                    .forEach(programNames::add);
        }
        Program p = scope == WhatsAppTemplateScope.COURSE ? entity.getProgram() : null;
        String primaryProgramName = p != null ? p.getName() : (!programNames.isEmpty() ? programNames.get(0) : null);
        String applicableSummary = scope == WhatsAppTemplateScope.GLOBAL
                ? "All Existing & Future Courses"
                : (course != null ? course.getCourseName() : "-");
        return CourseWhatsAppMessageResponse.builder()
                .id(entity.getId())
                .scope(scope)
                .scopeDisplay(scope.getDisplayName())
                .applicableCoursesSummary(applicableSummary)
                .courseId(course != null ? course.getId() : null)
                .courseName(course != null ? course.getCourseName() : null)
                .courseCode(course != null ? course.getCourseCode() : null)
                .courseFees(course != null ? resolveCourseFeesDisplay(course, infoPanel) : null)
                .courseDuration(course != null ? resolveCourseDurationDisplay(course, infoPanel) : null)
                .programId(p != null ? p.getId() : null)
                .programName(primaryProgramName)
                .programs(programNames)
                .messageType(entity.getMessageType())
                .messageTypeDisplay(entity.getMessageType().getDisplayName())
                .title(entity.getTitle())
                .messageBody(entity.getMessageBody())
                .enabled(entity.isEnabled())
                .notes(entity.getNotes())
                .hasPoster(hasPoster)
                .activePosterCount(activePosterCount)
                .posterImageId(poster != null && fileStorageService.exists(poster.getImageUrl()) ? poster.getId() : null)
                .posterDisplayName(poster != null ? poster.getDisplayName() : null)
                .posterFileEndpoint(poster != null && fileStorageService.exists(poster.getImageUrl())
                        ? buildPosterFileEndpoint(course.getId(), poster.getId())
                        : null)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }

    private WhatsAppTemplateScope effectiveScope(CourseWhatsAppMessage entity) {
        if (entity == null) {
            return WhatsAppTemplateScope.COURSE;
        }
        if (entity.getTemplateScope() != null) {
            return entity.getTemplateScope();
        }
        return entity.getCourse() != null ? WhatsAppTemplateScope.COURSE : WhatsAppTemplateScope.GLOBAL;
    }

    private WhatsAppTemplateScope resolveRequestedScope(
            CourseWhatsAppMessageRequest request,
            WhatsAppTemplateScope fallback) {
        if (request != null && request.getScope() != null) {
            return request.getScope();
        }
        if (request != null && request.getCourseId() != null) {
            return WhatsAppTemplateScope.COURSE;
        }
        return fallback != null ? fallback : WhatsAppTemplateScope.COURSE;
    }

    private void enforceGlobalTemplateManageAccess() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities() == null || auth.getAuthorities().isEmpty()) {
            return;
        }
        boolean allowed = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> PermissionType.WHATSAPP_TEMPLATE_GLOBAL_MANAGE.name().equals(a)
                        || "ROLE_ADMIN".equals(a)
                        || "ROLE_SUPER_ADMIN".equals(a)
                        || "ADMIN".equals(a)
                        || "SUPER_ADMIN".equals(a));
        if (!allowed) {
            throw new AccessDeniedException("Required permission: " + PermissionType.WHATSAPP_TEMPLATE_GLOBAL_MANAGE.name());
        }
    }

    private TemplateResolution resolveTemplateWithPrecedence(
            Course course,
            WhatsAppMessageType messageType,
            CourseWhatsAppMessage courseTemplate,
            CourseWhatsAppMessage globalTemplate) {
        String typeDisplay = messageType != null ? messageType.getDisplayName() : "";
        if (courseTemplate != null && !courseTemplate.isDeleted() && courseTemplate.isEnabled()) {
            return new TemplateResolution(courseTemplate, courseTemplate, null);
        }
        if (globalTemplate != null && !globalTemplate.isDeleted() && globalTemplate.isEnabled()) {
            return new TemplateResolution(globalTemplate, globalTemplate, null);
        }
        if (courseTemplate != null && !courseTemplate.isDeleted() && !courseTemplate.isEnabled()) {
            return new TemplateResolution(
                    null,
                    courseTemplate,
                    "Configured " + typeDisplay + " message for " + course.getCourseName() + " is disabled.");
        }
        if (globalTemplate != null && !globalTemplate.isDeleted() && !globalTemplate.isEnabled()) {
            return new TemplateResolution(
                    null,
                    globalTemplate,
                    "Global " + typeDisplay + " template is currently disabled, and no active course-specific template is configured for "
                            + course.getCourseName() + ".");
        }
        return new TemplateResolution(
                null,
                null,
                "No " + typeDisplay + " WhatsApp message is configured for " + course.getCourseName() + ".");
    }

    private record TemplateResolution(
            CourseWhatsAppMessage effectiveTemplate,
            CourseWhatsAppMessage candidateTemplate,
            String errorMessage) {}

    private record PosterResolution(
            CourseImage selectedPoster,
            UUID defaultPosterId,
            List<CoursePosterDTO> availablePosters,
            String posterWarning) {}

    private WhatsAppAttemptLogResponse toLogResponse(StudentWhatsAppMessageLog entity) {
        return WhatsAppAttemptLogResponse.builder()
                .id(entity.getId())
                .leadId(entity.getLead() != null ? entity.getLead().getId() : null)
                .courseId(entity.getCourse() != null ? entity.getCourse().getId() : null)
                .courseName(entity.getCourse() != null ? entity.getCourse().getCourseName() : null)
                .templateId(entity.getCourseWhatsAppMessage() != null ? entity.getCourseWhatsAppMessage().getId() : null)
                .posterImageId(entity.getPosterImageId())
                .messageType(entity.getMessageType())
                .messageTypeDisplay(entity.getMessageType().getDisplayName())
                .initiatingUserId(entity.getInitiatingUserId())
                .initiatingUserName(entity.getInitiatingUserName())
                .assignedCounselorId(entity.getAssignedCounselorId())
                .assignedCounselorName(entity.getAssignedCounselorName())
                .recipientPhoneMasked(entity.getRecipientPhoneMasked())
                .alternateNumberUsed(entity.isAlternateNumberUsed())
                .resultStatus(entity.getResultStatus())
                .whatsAppOpened(entity.isWhatsAppOpened())
                .openedAt(entity.getOpenedAt())
                .details(entity.getDetails())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private String trimToNull(String s) {
        if (s == null) return null;
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private record RenderResult(String renderedText, List<String> errors) {}
}
