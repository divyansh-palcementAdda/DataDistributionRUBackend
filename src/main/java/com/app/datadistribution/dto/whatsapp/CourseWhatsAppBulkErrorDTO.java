package com.app.datadistribution.dto.whatsapp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWhatsAppBulkErrorDTO {
    private int rowNumber;
    private String programName;
    private String courseName;
    private String messageType;
    private String errorType;
    private String reason;
}
