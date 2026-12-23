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
public class CourseWhatsAppPreviewRequest {
    private UUID courseId;
    private UUID programId;
    private UUID leadId;
    private WhatsAppMessageType messageType;
    private String messageBody;
}
