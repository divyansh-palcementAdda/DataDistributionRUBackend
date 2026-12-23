package com.app.datadistribution.dto.whatsapp;

import java.util.List;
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
public class MultiCourseWhatsAppPrepareResponse {
    private UUID leadId;
    private String leadCode;
    private String studentName;
    private String primaryPhoneMasked;
    private String alternatePhoneMasked;
    private boolean registeredStudent;
    private String registrationStatus;
    private String leadStatusCode;
    private String assignedCounselorName;
    private WhatsAppMessageType messageType;
    private String messageTypeDisplay;
    private String journeyWarning;
    private List<PreparedCourseWhatsAppMessageDTO> items;
}
