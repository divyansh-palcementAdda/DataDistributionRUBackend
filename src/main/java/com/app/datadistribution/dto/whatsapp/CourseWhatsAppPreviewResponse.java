package com.app.datadistribution.dto.whatsapp;

import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWhatsAppPreviewResponse {
    private String renderedMessage;
    private boolean valid;
    private List<String> validationErrors;
    private Map<String, String> resolvedVariables;
}
