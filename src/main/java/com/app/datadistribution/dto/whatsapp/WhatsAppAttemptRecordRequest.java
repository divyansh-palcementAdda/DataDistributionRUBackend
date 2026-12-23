package com.app.datadistribution.dto.whatsapp;

import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppAttemptStatus;
import com.app.datadistribution.enums.WhatsAppMessageType;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WhatsAppAttemptRecordRequest {
    private UUID logId;
    private UUID courseId;
    private UUID templateId;
    private UUID posterImageId;

    @NotNull(message = "Message type is required")
    private WhatsAppMessageType messageType;

    @NotNull(message = "Attempt status is required")
    private WhatsAppAttemptStatus actionStatus;

    private boolean alternateNumberUsed;
    private String alternatePhoneNumber;
    private String alternateCountryCode;
    private String details;
}
