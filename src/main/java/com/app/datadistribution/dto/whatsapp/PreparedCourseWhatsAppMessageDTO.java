package com.app.datadistribution.dto.whatsapp;

import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppMessageType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreparedCourseWhatsAppMessageDTO {
    private UUID logId;
    private UUID courseId;
    private String courseName;
    private String courseCode;
    private String programName;
    private String courseFees;
    private String courseDuration;
    private WhatsAppMessageType messageType;
    private String messageTypeDisplay;
    private UUID templateId;
    private String renderedMessage;
    private String whatsAppUrl;
    private String whatsAppMobileUrl;
    private String whatsAppAppUrl;
    private String recipientPhoneMasked;
    private boolean alternateNumberUsed;
    private String academicCounselorName;
    private String registrationFormLink;
    private boolean hasPoster;
    private UUID posterImageId;
    private String posterDisplayName;
    private String posterFileName;
    private String posterFileEndpoint;
    private String posterWarning;
    private boolean valid;
    private String validationError;
    private String warning;
}
