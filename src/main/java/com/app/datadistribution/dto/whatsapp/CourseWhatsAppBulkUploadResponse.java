package com.app.datadistribution.dto.whatsapp;

import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CourseWhatsAppBulkUploadResponse {
    private UUID importId;
    private String fileName;
    private int totalRows;
    private int importedCount;
    private int updatedCount;
    private int failedCount;
    private int duplicateCount;
    private int mappingErrorCount;
    private boolean errorReportAvailable;
    private List<CourseWhatsAppBulkErrorDTO> errors;
}
