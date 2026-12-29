package com.app.datadistribution.dto.datacenter;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
public class DataCenterBulkImportResponse {

    private UUID batchId;
    private String batchCode;
    private String fileName;
    private String status;
    private int totalRows;
    private int acceptedRows;
    private int duplicateRows;
    private int failedRows;
    private int updatedRows;
    private LocalDateTime uploadedAt;
    private String uploadedBy;

    @Builder.Default
    private List<RowIssue> errors = new ArrayList<>();

    @Builder.Default
    private List<DuplicateMatch> duplicates = new ArrayList<>();

    @Builder.Default
    private List<PreviewRow> previewRows = new ArrayList<>();

    @Builder.Default
    private List<ColumnMappingItem> detectedColumns = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RowIssue {
        private int rowNumber;
        private String studentPhone;
        private String studentName;
        private String reason;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DuplicateMatch {
        private int rowNumber;
        private String studentPhone;
        private String normalizedPhone;
        private UUID existingRecordId;
        private String existingRecordCode;
        private String existingStage;
        private String existingStudentName;
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PreviewRow {
        private int rowNumber;
        private String studentPhone;
        private String normalizedPhone;
        private String fullName;
        private String city;
        private String state;
        private String status; // VALID, DUPLICATE, ERROR
        private String message;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ColumnMappingItem {
        private int columnIndex;
        private String excelHeader;
        private String mappedField;
    }
}
