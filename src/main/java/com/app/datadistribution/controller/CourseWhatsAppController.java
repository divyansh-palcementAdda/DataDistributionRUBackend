package com.app.datadistribution.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.common.ApiResponse;
import com.app.datadistribution.dto.whatsapp.CoursePosterDTO;
import com.app.datadistribution.dto.whatsapp.CoursePosterMetadataRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppBulkUploadResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppMessageResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewRequest;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppPreviewResponse;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppResolvedTemplateDTO;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareRequest;
import com.app.datadistribution.dto.whatsapp.MultiCourseWhatsAppPrepareResponse;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptLogResponse;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptRecordRequest;
import com.app.datadistribution.dto.whatsapp.WhatsAppMessageTypeOptionDTO;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.service.interfaces.ICourseWhatsAppBulkImportService;
import com.app.datadistribution.service.interfaces.ICourseWhatsAppService;
import com.app.datadistribution.service.interfaces.ICrmConfigService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/whatsapp")
@RequiredArgsConstructor
@Tag(name = "Course & Student WhatsApp Messaging", description = "Dynamic course WhatsApp message templates, Excel bulk import, multi-course student personalization and audit history")
public class CourseWhatsAppController {

    private final ICourseWhatsAppService whatsAppService;
    private final ICourseWhatsAppBulkImportService bulkImportService;
    private final ICrmConfigService crmConfigService;

    @GetMapping("/message-types")
    @PreAuthorize("hasAnyAuthority('COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE')")
    @Operation(summary = "List available WhatsApp journey message types")
    public ResponseEntity<ApiResponse<List<WhatsAppMessageTypeOptionDTO>>> getMessageTypes() {
        return ResponseEntity.ok(ApiResponse.success(
                "WhatsApp message types retrieved successfully",
                whatsAppService.getMessageTypes(),
                HttpStatus.OK.value()));
    }

    @GetMapping("/runtime-config")
    @PreAuthorize("hasAnyAuthority('COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE')")
    @Operation(summary = "Retrieve read-only WhatsApp messaging configuration such as registration form link status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRuntimeConfig() {
        String regUrl = crmConfigService.getRegistrationFormUrl().orElse("");
        return ResponseEntity.ok(ApiResponse.success(
                "WhatsApp runtime config retrieved successfully",
                Map.of(
                        "registrationFormUrl", regUrl,
                        "registrationFormConfigured", !regUrl.isBlank()
                ),
                HttpStatus.OK.value()));
    }

    @GetMapping("/course-messages")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_VIEW')")
    @Operation(summary = "List configured Course & Global WhatsApp templates with filters and pagination")
    public ResponseEntity<ApiResponse<Page<CourseWhatsAppMessageResponse>>> getCourseMessages(
            @RequestParam(required = false) UUID courseId,
            @RequestParam(required = false) UUID programId,
            @RequestParam(required = false) WhatsAppMessageType messageType,
            @RequestParam(required = false) WhatsAppTemplateScope scope,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course WhatsApp messages retrieved successfully",
                whatsAppService.getMessages(courseId, programId, messageType, scope, enabled, search, pageable),
                HttpStatus.OK.value()));
    }

    @GetMapping("/course-messages/resolve")
    @PreAuthorize("hasAnyAuthority('COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE')")
    @Operation(summary = "Resolve the effective WhatsApp template (course-specific first, global fallback) and active posters for a course")
    public ResponseEntity<ApiResponse<CourseWhatsAppResolvedTemplateDTO>> resolveTemplateForCourse(
            @RequestParam UUID courseId,
            @RequestParam WhatsAppMessageType messageType) {
        return ResponseEntity.ok(ApiResponse.success(
                "Resolved WhatsApp template retrieved successfully",
                whatsAppService.resolveTemplateForCourse(courseId, messageType),
                HttpStatus.OK.value()));
    }

    @GetMapping("/course-messages/{id}")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_VIEW')")
    @Operation(summary = "Get a Course WhatsApp message by ID")
    public ResponseEntity<ApiResponse<CourseWhatsAppMessageResponse>> getCourseMessageById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course WhatsApp message retrieved successfully",
                whatsAppService.getMessageById(id),
                HttpStatus.OK.value()));
    }

    @PostMapping("/course-messages")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_CREATE') and (#request.scope != T(com.app.datadistribution.enums.WhatsAppTemplateScope).GLOBAL or hasAuthority('WHATSAPP_TEMPLATE_GLOBAL_MANAGE'))")
    @Operation(summary = "Create a Course-specific or Global WhatsApp message template")
    public ResponseEntity<ApiResponse<CourseWhatsAppMessageResponse>> createCourseMessage(
            @Valid @RequestBody CourseWhatsAppMessageRequest request) throws BadRequestException {
        CourseWhatsAppMessageResponse created = whatsAppService.createMessage(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Course WhatsApp message created successfully", created, HttpStatus.CREATED.value()));
    }

    @PutMapping("/course-messages/{id}")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_UPDATE') and (#request.scope != T(com.app.datadistribution.enums.WhatsAppTemplateScope).GLOBAL or hasAuthority('WHATSAPP_TEMPLATE_GLOBAL_MANAGE'))")
    @Operation(summary = "Update a Course-specific or Global WhatsApp message template")
    public ResponseEntity<ApiResponse<CourseWhatsAppMessageResponse>> updateCourseMessage(
            @PathVariable UUID id,
            @Valid @RequestBody CourseWhatsAppMessageRequest request) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Course WhatsApp message updated successfully",
                whatsAppService.updateMessage(id, request),
                HttpStatus.OK.value()));
    }

    @PatchMapping("/course-messages/{id}/toggle-enabled")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_UPDATE')")
    @Operation(summary = "Enable or disable a Course WhatsApp message")
    public ResponseEntity<ApiResponse<CourseWhatsAppMessageResponse>> toggleEnabled(
            @PathVariable UUID id,
            @RequestParam boolean enabled) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course WhatsApp message status updated successfully",
                whatsAppService.toggleEnabled(id, enabled),
                HttpStatus.OK.value()));
    }

    @DeleteMapping("/course-messages/{id}")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_DELETE')")
    @Operation(summary = "Soft delete a Course WhatsApp message")
    public ResponseEntity<ApiResponse<Void>> deleteCourseMessage(@PathVariable UUID id) {
        whatsAppService.deleteMessage(id);
        return ResponseEntity.ok(ApiResponse.success("Course WhatsApp message deleted successfully", null, HttpStatus.OK.value()));
    }

    @PostMapping("/course-messages/preview")
    @PreAuthorize("hasAnyAuthority('COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE')")
    @Operation(summary = "Preview rendered WhatsApp template using live Course/Lead variables")
    public ResponseEntity<ApiResponse<CourseWhatsAppPreviewResponse>> previewTemplate(
            @RequestBody CourseWhatsAppPreviewRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "WhatsApp template preview generated",
                whatsAppService.previewTemplate(request),
                HttpStatus.OK.value()));
    }

    @PostMapping(value = "/course-messages/bulk-import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_BULK_IMPORT')")
    @Operation(summary = "Bulk import Course WhatsApp messages from Excel (.xlsx/.xls)")
    public ResponseEntity<ApiResponse<CourseWhatsAppBulkUploadResponse>> bulkImport(
            @RequestParam("file") MultipartFile file) throws BadRequestException {
        CourseWhatsAppBulkUploadResponse response = bulkImportService.importExcel(file);
        return ResponseEntity.ok(ApiResponse.success(
                "Course WhatsApp messages bulk import processed",
                response,
                HttpStatus.OK.value()));
    }

    @GetMapping("/course-messages/bulk-import/template")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_BULK_IMPORT')")
    @Operation(summary = "Download sample Excel template for Course WhatsApp messages")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] bytes = bulkImportService.generateTemplate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=course_whatsapp_messages_template.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @GetMapping("/course-messages/bulk-import/{importId}/error-file")
    @PreAuthorize("hasAuthority('COURSE_WHATSAPP_MESSAGE_BULK_IMPORT')")
    @Operation(summary = "Download Excel error report for a bulk import run")
    public ResponseEntity<byte[]> downloadErrorFile(@PathVariable UUID importId) {
        byte[] bytes = bulkImportService.getErrorFile(importId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=course_whatsapp_import_errors_" + importId + ".xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }

    @PostMapping("/leads/{leadId}/prepare")
    @PreAuthorize("hasAuthority('STUDENT_WHATSAPP_MESSAGE_PREPARE')")
    @Operation(summary = "Prepare personalized WhatsApp messages and wa.me links for one or more courses")
    public ResponseEntity<ApiResponse<MultiCourseWhatsAppPrepareResponse>> prepareStudentMessages(
            @PathVariable UUID leadId,
            @Valid @RequestBody MultiCourseWhatsAppPrepareRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Personalized WhatsApp messages prepared",
                whatsAppService.prepareMultiCourseMessages(leadId, request),
                HttpStatus.OK.value()));
    }

    @PostMapping("/leads/{leadId}/attempts")
    @PreAuthorize("hasAuthority('STUDENT_WHATSAPP_MESSAGE_SEND_ACTION')")
    @Operation(summary = "Record user-initiated WhatsApp open, alternate-number open, or cancellation audit event")
    public ResponseEntity<ApiResponse<WhatsAppAttemptLogResponse>> recordAttempt(
            @PathVariable UUID leadId,
            @Valid @RequestBody WhatsAppAttemptRecordRequest request) throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "WhatsApp messaging action recorded",
                whatsAppService.recordAttempt(leadId, request),
                HttpStatus.OK.value()));
    }

    @GetMapping("/leads/{leadId}/history")
    @PreAuthorize("hasAuthority('STUDENT_WHATSAPP_MESSAGE_HISTORY_VIEW')")
    @Operation(summary = "View student WhatsApp messaging audit history")
    public ResponseEntity<ApiResponse<Page<WhatsAppAttemptLogResponse>>> getLeadHistory(
            @PathVariable UUID leadId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable)
            throws BadRequestException, UnauthorizedException {
        return ResponseEntity.ok(ApiResponse.success(
                "Student WhatsApp messaging history retrieved",
                whatsAppService.getLeadHistory(leadId, pageable),
                HttpStatus.OK.value()));
    }

    @GetMapping("/courses/{courseId}/poster")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_VIEW', 'COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE', 'COURSE_IMAGE_VIEW', 'COURSE_VIEW')")
    @Operation(summary = "Get configured primary/default WhatsApp poster metadata for a course")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> getCoursePoster(@PathVariable UUID courseId) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course poster details retrieved",
                whatsAppService.getCoursePoster(courseId),
                HttpStatus.OK.value()));
    }

    @GetMapping("/courses/{courseId}/posters")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_VIEW', 'COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE', 'COURSE_IMAGE_VIEW', 'COURSE_VIEW')")
    @Operation(summary = "List all Course Poster images for a course")
    public ResponseEntity<ApiResponse<List<CoursePosterDTO>>> getCoursePosters(
            @PathVariable UUID courseId,
            @RequestParam(value = "activeOnly", defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course posters retrieved successfully",
                whatsAppService.getCoursePosters(courseId, activeOnly),
                HttpStatus.OK.value()));
    }

    @GetMapping("/courses/{courseId}/poster/file")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_VIEW', 'COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE', 'COURSE_IMAGE_VIEW', 'COURSE_VIEW')")
    @Operation(summary = "Stream authenticated Course Poster image bytes")
    public ResponseEntity<byte[]> getCoursePosterFile(
            @PathVariable UUID courseId,
            @RequestParam(value = "posterId", required = false) UUID posterId) throws BadRequestException {
        ICourseWhatsAppService.PosterFileData fileData = posterId != null
                ? whatsAppService.getCoursePosterFile(courseId, posterId)
                : whatsAppService.getCoursePosterFile(courseId);
        MediaType mediaType = MediaType.parseMediaType(fileData.contentType());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileData.fileName() + "\"")
                .cacheControl(CacheControl.noCache())
                .contentType(mediaType)
                .body(fileData.bytes());
    }

    @GetMapping("/courses/{courseId}/posters/{posterId}/file")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_VIEW', 'COURSE_WHATSAPP_MESSAGE_VIEW', 'STUDENT_WHATSAPP_MESSAGE_PREPARE', 'COURSE_IMAGE_VIEW', 'COURSE_VIEW')")
    @Operation(summary = "Stream authenticated Course Poster image bytes by poster ID")
    public ResponseEntity<byte[]> getCoursePosterFileById(
            @PathVariable UUID courseId,
            @PathVariable UUID posterId) throws BadRequestException {
        ICourseWhatsAppService.PosterFileData fileData = whatsAppService.getCoursePosterFile(courseId, posterId);
        MediaType mediaType = MediaType.parseMediaType(fileData.contentType());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + fileData.fileName() + "\"")
                .cacheControl(CacheControl.noCache())
                .contentType(mediaType)
                .body(fileData.bytes());
    }

    @PostMapping(value = "/courses/{courseId}/posters", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPLOAD', 'COURSE_IMAGE_UPLOAD', 'COURSE_WHATSAPP_MESSAGE_CREATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_UPDATE')")
    @Operation(summary = "Upload one or multiple Course Poster images for a course")
    public ResponseEntity<ApiResponse<List<CoursePosterDTO>>> uploadCoursePosters(
            @PathVariable UUID courseId,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "file", required = false) MultipartFile singleFile,
            @RequestParam(value = "displayNames", required = false) List<String> displayNames,
            @RequestParam(value = "displayName", required = false) String singleDisplayName,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "category", required = false) String category) throws BadRequestException {
        List<MultipartFile> effectiveFiles = (files != null && !files.isEmpty())
                ? files
                : (singleFile != null ? List.of(singleFile) : List.of());
        List<String> effectiveNames = (displayNames != null && !displayNames.isEmpty())
                ? displayNames
                : (singleDisplayName != null ? List.of(singleDisplayName) : List.of());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Course poster(s) uploaded successfully",
                        whatsAppService.uploadCoursePosters(courseId, effectiveFiles, effectiveNames, description, category),
                        HttpStatus.CREATED.value()));
    }

    @PutMapping("/courses/{courseId}/posters/{posterId}")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPDATE', 'COURSE_IMAGE_UPDATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_UPDATE')")
    @Operation(summary = "Update Course Poster metadata (name, description, category, order, active, default)")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> updateCoursePosterMetadata(
            @PathVariable UUID courseId,
            @PathVariable UUID posterId,
            @Valid @RequestBody CoursePosterMetadataRequest request) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Course poster metadata updated successfully",
                whatsAppService.updateCoursePosterMetadata(courseId, posterId, request),
                HttpStatus.OK.value()));
    }

    @PutMapping(value = "/courses/{courseId}/posters/{posterId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPLOAD', 'COURSE_POSTER_UPDATE', 'COURSE_IMAGE_UPDATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_UPDATE')")
    @Operation(summary = "Replace an existing Course Poster image file")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> replaceCoursePosterFile(
            @PathVariable UUID courseId,
            @PathVariable UUID posterId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "displayName", required = false) String displayName,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "category", required = false) String category) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Course poster image file replaced successfully",
                whatsAppService.replaceCoursePosterFile(courseId, posterId, file, displayName, description, category),
                HttpStatus.OK.value()));
    }

    @PatchMapping("/courses/{courseId}/posters/{posterId}/toggle-active")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPDATE', 'COURSE_IMAGE_UPDATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_UPDATE')")
    @Operation(summary = "Enable or disable a specific Course Poster")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> toggleCoursePosterActive(
            @PathVariable UUID courseId,
            @PathVariable UUID posterId,
            @RequestParam boolean active) {
        return ResponseEntity.ok(ApiResponse.success(
                "Course poster status updated successfully",
                whatsAppService.toggleCoursePosterActive(courseId, posterId, active),
                HttpStatus.OK.value()));
    }

    @DeleteMapping("/courses/{courseId}/posters/{posterId}")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_DELETE', 'COURSE_IMAGE_DELETE', 'COURSE_WHATSAPP_MESSAGE_DELETE', 'COURSE_UPDATE')")
    @Operation(summary = "Delete a specific Course Poster")
    public ResponseEntity<ApiResponse<Void>> deleteCoursePoster(
            @PathVariable UUID courseId,
            @PathVariable UUID posterId) {
        whatsAppService.deleteCoursePoster(courseId, posterId);
        return ResponseEntity.ok(ApiResponse.success("Course poster deleted successfully", null, HttpStatus.OK.value()));
    }

    @PostMapping(value = "/courses/{courseId}/poster", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPLOAD', 'COURSE_WHATSAPP_MESSAGE_CREATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_IMAGE_UPLOAD', 'COURSE_UPDATE')")
    @Operation(summary = "Upload or replace Course Poster image")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> uploadCoursePoster(
            @PathVariable UUID courseId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "displayName", required = false) String displayName) throws BadRequestException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(
                        "Course poster image saved successfully",
                        whatsAppService.uploadOrReplaceCoursePoster(courseId, file, displayName),
                        HttpStatus.CREATED.value()));
    }

    @PutMapping(value = "/courses/{courseId}/poster", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_UPDATE', 'COURSE_POSTER_UPLOAD', 'COURSE_WHATSAPP_MESSAGE_CREATE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_IMAGE_UPLOAD', 'COURSE_UPDATE')")
    @Operation(summary = "Replace Course Poster image")
    public ResponseEntity<ApiResponse<CoursePosterDTO>> replaceCoursePoster(
            @PathVariable UUID courseId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "displayName", required = false) String displayName) throws BadRequestException {
        return ResponseEntity.ok(ApiResponse.success(
                "Course poster image replaced successfully",
                whatsAppService.uploadOrReplaceCoursePoster(courseId, file, displayName),
                HttpStatus.OK.value()));
    }

    @DeleteMapping("/courses/{courseId}/poster")
    @PreAuthorize("hasAnyAuthority('COURSE_POSTER_DELETE', 'COURSE_WHATSAPP_MESSAGE_DELETE', 'COURSE_WHATSAPP_MESSAGE_UPDATE', 'COURSE_IMAGE_DELETE', 'COURSE_UPDATE')")
    @Operation(summary = "Remove Course Poster image")
    public ResponseEntity<ApiResponse<Void>> removeCoursePoster(@PathVariable UUID courseId) {
        whatsAppService.removeCoursePoster(courseId);
        return ResponseEntity.ok(ApiResponse.success("Course poster image removed successfully", null, HttpStatus.OK.value()));
    }
}
