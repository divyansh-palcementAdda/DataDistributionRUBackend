package com.app.datadistribution.dto.whatsapp;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppMessageType;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MultiCourseWhatsAppPrepareRequest {

    @NotEmpty(message = "At least one course must be selected")
    private List<UUID> courseIds;

    @NotNull(message = "Message type is required")
    private WhatsAppMessageType messageType;

    private Map<UUID, UUID> selectedPosterIds;

    private Set<UUID> skipPosterCourseIds;

    private boolean useAlternateNumber;

    private String alternatePhoneNumber;

    private String alternateCountryCode;
}
