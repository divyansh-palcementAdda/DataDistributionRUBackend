package com.app.datadistribution.service.interfaces;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptLogResponse;
import com.app.datadistribution.dto.whatsapp.WhatsAppAttemptRecordRequest;
import com.app.datadistribution.dto.whatsapp.WhatsAppMessageTypeOptionDTO;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.UnauthorizedException;

public interface ICourseWhatsAppService {

    List<WhatsAppMessageTypeOptionDTO> getMessageTypes();

    default Page<CourseWhatsAppMessageResponse> getMessages(
            UUID courseId,
            UUID programId,
            WhatsAppMessageType messageType,
            Boolean enabled,
            String search,
            Pageable pageable) {
        return getMessages(courseId, programId, messageType, null, enabled, search, pageable);
    }

    Page<CourseWhatsAppMessageResponse> getMessages(
            UUID courseId,
            UUID programId,
            WhatsAppMessageType messageType,
            WhatsAppTemplateScope scope,
            Boolean enabled,
            String search,
            Pageable pageable);

    CourseWhatsAppMessageResponse getMessageById(UUID id);

    CourseWhatsAppMessageResponse createMessage(CourseWhatsAppMessageRequest request) throws BadRequestException;

    CourseWhatsAppMessageResponse updateMessage(UUID id, CourseWhatsAppMessageRequest request) throws BadRequestException;

    CourseWhatsAppMessageResponse toggleEnabled(UUID id, boolean enabled);

    void deleteMessage(UUID id);

    CourseWhatsAppResolvedTemplateDTO resolveTemplateForCourse(UUID courseId, WhatsAppMessageType messageType);

    CourseWhatsAppPreviewResponse previewTemplate(CourseWhatsAppPreviewRequest request)
            throws BadRequestException, UnauthorizedException;

    MultiCourseWhatsAppPrepareResponse prepareMultiCourseMessages(UUID leadId, MultiCourseWhatsAppPrepareRequest request)
            throws BadRequestException, UnauthorizedException;

    WhatsAppAttemptLogResponse recordAttempt(UUID leadId, WhatsAppAttemptRecordRequest request)
            throws BadRequestException, UnauthorizedException;

    Page<WhatsAppAttemptLogResponse> getLeadHistory(UUID leadId, Pageable pageable)
            throws BadRequestException, UnauthorizedException;

    CoursePosterDTO getCoursePoster(UUID courseId);

    List<CoursePosterDTO> getCoursePosters(UUID courseId, boolean activeOnly);

    CoursePosterDTO uploadOrReplaceCoursePoster(UUID courseId, MultipartFile file, String displayName)
            throws BadRequestException;

    List<CoursePosterDTO> uploadCoursePosters(
            UUID courseId,
            List<MultipartFile> files,
            List<String> displayNames,
            String description,
            String category) throws BadRequestException;

    CoursePosterDTO updateCoursePosterMetadata(UUID courseId, UUID posterId, CoursePosterMetadataRequest request)
            throws BadRequestException;

    CoursePosterDTO replaceCoursePosterFile(
            UUID courseId,
            UUID posterId,
            MultipartFile file,
            String displayName,
            String description,
            String category) throws BadRequestException;

    CoursePosterDTO toggleCoursePosterActive(UUID courseId, UUID posterId, boolean active);

    void deleteCoursePoster(UUID courseId, UUID posterId);

    void removeCoursePoster(UUID courseId);

    PosterFileData getCoursePosterFile(UUID courseId) throws BadRequestException;

    PosterFileData getCoursePosterFile(UUID courseId, UUID posterId) throws BadRequestException;

    record PosterFileData(byte[] bytes, String contentType, String fileName) {}
}
