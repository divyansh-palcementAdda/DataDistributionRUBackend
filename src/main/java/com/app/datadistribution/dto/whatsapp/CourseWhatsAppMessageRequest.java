package com.app.datadistribution.dto.whatsapp;

import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWhatsAppMessageRequest {

    private WhatsAppTemplateScope scope;

    private UUID courseId;

    private UUID programId;

    @NotNull(message = "Message type is required")
    private WhatsAppMessageType messageType;

    @Size(max = 200, message = "Title must not exceed 200 characters")
    private String title;

    @NotBlank(message = "Message body is required")
    private String messageBody;

    private Boolean enabled;

    @Size(max = 500, message = "Notes must not exceed 500 characters")
    private String notes;
}
