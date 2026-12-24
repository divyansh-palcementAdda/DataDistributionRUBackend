package com.app.datadistribution.dto.whatsapp;

import java.util.List;
import java.util.UUID;

import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWhatsAppResolvedTemplateDTO {
    private boolean found;
    private boolean enabled;
    private UUID courseId;
    private String courseName;
    private String courseCode;
    private WhatsAppMessageType messageType;
    private String messageTypeDisplay;
    private UUID templateId;
    private WhatsAppTemplateScope templateScope;
    private String templateScopeDisplay;
    private String title;
    private String messageBody;
    private String resolutionSource; // COURSE or GLOBAL
    private String warning;
    private UUID defaultPosterImageId;
    private List<CoursePosterDTO> availablePosters;
}
