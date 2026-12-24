package com.app.datadistribution.dto.whatsapp;

import java.time.LocalDateTime;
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
public class CourseWhatsAppMessageResponse {
    private UUID id;
    private WhatsAppTemplateScope scope;
    private String scopeDisplay;
    private String applicableCoursesSummary;
    private UUID courseId;
    private String courseName;
    private String courseCode;
    private String courseFees;
    private String courseDuration;
    private UUID programId;
    private String programName;
    private List<String> programs;
    private WhatsAppMessageType messageType;
    private String messageTypeDisplay;
    private String title;
    private String messageBody;
    private boolean enabled;
    private String notes;
    private boolean hasPoster;
    private int activePosterCount;
    private UUID posterImageId;
    private String posterDisplayName;
    private String posterFileEndpoint;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private String updatedBy;
}
