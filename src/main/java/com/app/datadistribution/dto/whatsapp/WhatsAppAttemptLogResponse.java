package com.app.datadistribution.dto.whatsapp;

import java.time.LocalDateTime;
import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsAppAttemptLogResponse {
    private UUID id;
    private UUID leadId;
    private UUID courseId;
    private String courseName;
    private UUID templateId;
    private UUID posterImageId;
    private WhatsAppMessageType messageType;
    private String messageTypeDisplay;
    private UUID initiatingUserId;
    private String initiatingUserName;
    private UUID assignedCounselorId;
    private String assignedCounselorName;
    private String recipientPhoneMasked;
    private boolean alternateNumberUsed;
    private WhatsAppAttemptStatus resultStatus;
    private boolean whatsAppOpened;
    private LocalDateTime openedAt;
    private String details;
    private LocalDateTime createdAt;
}
