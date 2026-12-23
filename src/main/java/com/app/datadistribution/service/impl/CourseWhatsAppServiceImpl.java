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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.dto.whatsapp.CoursePosterDTO;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewResponse;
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
import com.app.datadistribution.enums.RegistrationStatus;
import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;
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
            Boolean enabled,
            String search,
            Pageable pageable) {

        Specification<CourseWhatsAppMessage> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (programId != null) {
                Join<CourseWhatsAppMessage, Course> courseJoin = root.join("course", JoinType.INNER);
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
                Join<CourseWhatsAppMessage, Course> courseJoin = root.join("course", JoinType.INNER);
                Join<CourseWhatsAppMessage, Program> programJoin = root.join("program", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(courseJoin.get("courseName")), pattern),
                        cb.like(cb.lower(courseJoin.get("courseCode")), pattern),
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
        Course course = resolveCourse(request.getCourseId());
        Program program = resolveOptionalProgramForCourse(request.getProgramId(), course);

        Optional<CourseWhatsAppMessage> existingOpt =
                messageRepository.findByCourseIdAndMessageType(course.getId(), request.getMessageType());
        if (existingOpt.isPresent() && !existingOpt.get().isDeleted()) {
            throw new BadRequestException("A " + request.getMessageType().getDisplayName()
                    + " WhatsApp message already exists for course '" + course.getCourseName() + "'.");
        }

        validateTemplatePlaceholdersSyntax(request.getMessageBody());

        CourseWhatsAppMessage entity = existingOpt.orElseGet(CourseWhatsAppMessage::new);
        entity.setDeleted(false);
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

        Course course = resolveCourse(request.getCourseId());
        Program program = resolveOptionalProgramForCourse(request.getProgramId(), course);

        if (!entity.getCourse().getId().equals(course.getId()) || entity.getMessageType() != request.getMessageType()) {
            Optional<CourseWhatsAppMessage> conflict =
                    messageRepository.findByCourseIdAndMessageTypeAndIsDeletedFalse(course.getId(), request.getMessageType());
            if (conflict.isPresent() && !conflict.get().getId().equals(id)) {
                throw new BadRequestException("Another " + request.getMessageType().getDisplayName()
                        + " WhatsApp message already exists for course '" + course.getCourseName() + "'.");
            }
        }

        validateTemplatePlaceholdersSyntax(request.getMessageBody());

        entity.setCourse(course);
        entity.setProgram(program);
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
        entity.setEnabled(enabled);
        return toResponse(messageRepository.save(entity));
    }

    @Override
    @Transactional
    public void deleteMessage(UUID id) {
        CourseWhatsAppMessage entity = messageRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new ResourcesNotFoundException("Course WhatsApp message not found with id: " + id));
        entity.setDeleted(true);
        entity.setEnabled(false);
        messageRepository.save(entity);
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

        Map<UUID, CourseWhatsAppMessage> templateMap = messageRepository
                .findByCourseIdsAndMessageTypeAndIsDeletedFalse(orderedCourseIds, request.getMessageType())
                .stream()
                .collect(Collectors.toMap(m -> m.getCourse().getId(), m -> m, (a, b) -> a));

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
            CourseWhatsAppMessage template = templateMap.get(courseId);
            Program preferredProgram = template != null ? template.getProgram() : null;
            String programDisplay = resolveProgramDisplay(lead, course, preferredProgram);
            CourseImage poster = resolveCoursePosterImage(course.getId());
            boolean hasPoster = poster != null && fileStorageService.exists(poster.getImageUrl());
            String posterEndpoint = hasPoster ? buildPosterFileEndpoint(course.getId()) : null;
            String posterWarning = hasPoster ? null
                    : "No Course Poster image is configured for " + course.getCourseName() + ". Continuing with text-only message.";

            if (template == null) {
                String errorMsg = "No " + request.getMessageType().getDisplayName()
                        + " WhatsApp message is configured for " + course.getCourseName() + ".";
                StudentWhatsAppMessageLog failedLog = saveAuditLog(
                        lead, course, null, poster != null ? poster.getId() : null, request.getMessageType(),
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
                        .alternateNumberUsed(alternateUsed)
                        .academicCounselorName(counselorDisplayName)
                        .hasPoster(hasPoster)
                        .posterImageId(hasPoster ? poster.getId() : null)
                        .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                        .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                        .posterFileEndpoint(posterEndpoint)
                        .posterWarning(posterWarning)
                        .valid(false)
                        .validationError(errorMsg)
                        .build());
                continue;
            }

            if (!template.isEnabled()) {
                String errorMsg = "Configured " + request.getMessageType().getDisplayName()
                        + " message for " + course.getCourseName() + " is disabled.";
                StudentWhatsAppMessageLog failedLog = saveAuditLog(
                        lead, course, template, poster != null ? poster.getId() : null, request.getMessageType(),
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
                        .templateId(template.getId())
                        .alternateNumberUsed(alternateUsed)
                        .academicCounselorName(counselorDisplayName)
                        .hasPoster(hasPoster)
                        .posterImageId(hasPoster ? poster.getId() : null)
                        .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                        .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                        .posterFileEndpoint(posterEndpoint)
                        .posterWarning(posterWarning)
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
                        lead, course, template, poster != null ? poster.getId() : null, request.getMessageType(),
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
                        .renderedMessage(renderResult.renderedText)
                        .recipientPhoneMasked(maskedTargetPhone)
                        .alternateNumberUsed(alternateUsed)
                        .academicCounselorName(counselorDisplayName)
                        .registrationFormLink(registrationUrlOpt.orElse(null))
                        .hasPoster(hasPoster)
                        .posterImageId(hasPoster ? poster.getId() : null)
                        .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                        .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                        .posterFileEndpoint(posterEndpoint)
                        .posterWarning(posterWarning)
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
                    .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                    .posterFileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                    .posterFileEndpoint(posterEndpoint)
                    .posterWarning(posterWarning)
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
        return toPosterDto(course, poster);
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
                .displayOrder(0)
                .active(true)
                .build());

        config.setWhatsappImage(newPoster);
        configRepository.save(config);

        cleanupPosterIfUnreferenced(config, previousPoster);
        log.info("Uploaded/replaced WhatsApp poster {} for course {}", newPoster.getId(), course.getCourseName());
        return toPosterDto(course, newPoster);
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
        byte[] bytes = fileStorageService.loadFileBytes(poster.getImageUrl());
        if (bytes == null || bytes.length == 0) {
            throw new ResourcesNotFoundException("Poster image file not found on storage for course: " + course.getCourseName());
        }
        String mediaType = fileStorageService.detectMediaType(poster.getImageUrl());
        String fileName = extractFileName(poster.getImageUrl(), course.getCourseCode());
        return new PosterFileData(bytes, mediaType, fileName);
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
        List<CourseImage> activeImages =
                courseImageRepository.findByCourseIdAndActiveTrueAndIsDeletedFalseOrderByDisplayOrderAsc(courseId);
        return (activeImages != null && !activeImages.isEmpty()) ? activeImages.get(0) : null;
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
        boolean hasPoster = poster != null && fileStorageService.exists(poster.getImageUrl());
        return CoursePosterDTO.builder()
                .courseId(course.getId())
                .courseName(course.getCourseName())
                .courseCode(course.getCourseCode())
                .hasPoster(hasPoster)
                .posterImageId(hasPoster ? poster.getId() : null)
                .displayName(hasPoster ? poster.getDisplayName() : null)
                .fileName(hasPoster ? extractFileName(poster.getImageUrl(), course.getCourseCode()) : null)
                .contentType(hasPoster ? fileStorageService.detectMediaType(poster.getImageUrl()) : null)
                .posterFileEndpoint(hasPoster ? buildPosterFileEndpoint(course.getId()) : null)
                .updatedAt(hasPoster ? poster.getUpdatedAt() : null)
                .build();
    }

    private String buildPosterFileEndpoint(UUID courseId) {
        return "/api/whatsapp/courses/" + courseId + "/poster/file";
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
        Course course = entity.getCourse();
        CourseInfoPanel infoPanel = course != null ? resolveActiveInfoPanel(course.getId()) : null;
        CourseImage poster = course != null ? resolveCoursePosterImage(course.getId()) : null;
        boolean hasPoster = poster != null && fileStorageService.exists(poster.getImageUrl());
        List<String> programNames = new ArrayList<>();
        if (course != null && course.getPrograms() != null) {
            course.getPrograms().stream()
                    .filter(p -> !p.isDeleted() && hasText(p.getName()))
                    .map(p -> p.getName().trim())
                    .sorted()
                    .forEach(programNames::add);
        }
        Program p = entity.getProgram();
        String primaryProgramName = p != null ? p.getName() : (!programNames.isEmpty() ? programNames.get(0) : null);
        return CourseWhatsAppMessageResponse.builder()
                .id(entity.getId())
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
                .posterImageId(hasPoster ? poster.getId() : null)
                .posterDisplayName(hasPoster ? poster.getDisplayName() : null)
                .posterFileEndpoint(hasPoster ? buildPosterFileEndpoint(course.getId()) : null)
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .updatedBy(entity.getUpdatedBy())
                .build();
    }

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
