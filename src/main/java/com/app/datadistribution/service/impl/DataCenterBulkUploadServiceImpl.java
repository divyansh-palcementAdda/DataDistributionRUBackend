package com.app.datadistribution.service.impl;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.common.PageResponseDTO;
import com.app.datadistribution.common.bulkupload.BulkUploadFieldDefinition;
import com.app.datadistribution.common.bulkupload.BulkUploadHeaderMappingResult;
import com.app.datadistribution.common.bulkupload.BulkUploadHeaderNormalizer;
import com.app.datadistribution.common.bulkupload.BulkUploadHeaderParser;
import com.app.datadistribution.common.bulkupload.ExcelCellReader;
import com.app.datadistribution.dto.datacenter.DataCenterBulkImportResponse;
import com.app.datadistribution.dto.datacenter.DataCenterImportBatchResponse;
import com.app.datadistribution.entity.Board;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseType;
import com.app.datadistribution.entity.DataCenterImportBatch;
import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.entity.Grade;
import com.app.datadistribution.entity.LeadSource;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.entity.Stream;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.enums.DataCenterAuditActionType;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterPhoneOwnership;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;
import com.app.datadistribution.enums.PermissionType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.exception.UnauthorizedException;
import com.app.datadistribution.repository.BoardRepository;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseTypeRepository;
import com.app.datadistribution.repository.DataCenterImportBatchRepository;
import com.app.datadistribution.repository.DataCenterRecordRepository;
import com.app.datadistribution.repository.GradeRepository;
import com.app.datadistribution.repository.LeadSourceRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.repository.StreamRepository;
import com.app.datadistribution.service.interfaces.ILeadDeduplicationService;
import com.app.datadistribution.service.interfaces.ILocationService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataCenterBulkUploadServiceImpl {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final DataCenterRecordRepository recordRepository;
    private final DataCenterImportBatchRepository batchRepository;
    private final DataCenterAccessService accessService;
    private final DataCenterRecordServiceImpl recordService;
    private final ILeadDeduplicationService deduplicationService;
    private final ILocationService locationService;
    private final GradeRepository gradeRepository;
    private final BoardRepository boardRepository;
    private final StreamRepository streamRepository;
    private final CourseTypeRepository courseTypeRepository;
    private final CourseRepository courseRepository;
    private final ProgramRepository programRepository;

    @Autowired(required = false)
    private LeadSourceRepository leadSourceRepository;

    @Autowired(required = false)
    private DataCenterDistributionService distributionService;

    public void setLeadSourceRepository(LeadSourceRepository leadSourceRepository) {
        this.leadSourceRepository = leadSourceRepository;
    }

    public void setDistributionService(DataCenterDistributionService distributionService) {
        this.distributionService = distributionService;
    }

    /**
     * Strict 4-column Collected Data Excel upload template matching Stage 1 collection form.
     */
    public static final List<BulkUploadFieldDefinition> TEMPLATE_DEFINITIONS = List.of(
            BulkUploadFieldDefinition.builder()
                    .headerName("Student Phone Number")
                    .fieldKey("studentPhone")
                    .required(true)
                    .dataType("Phone")
                    .sampleValue("9876543210")
                    .aliases(Set.of("phone", "phone number", "mobile", "mobile number", "contact", "contact number", "student phone", "whatsapp"))
                    .description("Mandatory student phone number (10 digits normalized)")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Source")
                    .fieldKey("collectionSource")
                    .required(true)
                    .dataType("Master")
                    .sampleValue("Website")
                    .aliases(Set.of("collection source", "lead source", "source name", "source code", "original import source"))
                    .description("Mandatory active Source name or code matching Source master")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Student Name")
                    .fieldKey("fullName")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Rahul Sharma")
                    .aliases(Set.of("name", "full name", "candidate name", "student full name"))
                    .description("Optional at collection stage")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Stream")
                    .fieldKey("stream")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("Science")
                    .aliases(Set.of("academic stream"))
                    .description("Optional academic stream matching Stream master")
                    .build()
    );

    public static final List<BulkUploadFieldDefinition> FIELD_DEFINITIONS = List.of(
            BulkUploadFieldDefinition.builder()
                    .headerName("Student Phone Number")
                    .fieldKey("studentPhone")
                    .required(true)
                    .dataType("Phone")
                    .sampleValue("9876543210")
                    .aliases(Set.of("phone", "phone number", "mobile", "mobile number", "contact", "contact number", "student phone", "whatsapp"))
                    .description("Mandatory student phone number (10 digits normalized)")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Student Name")
                    .fieldKey("fullName")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Rahul Sharma")
                    .aliases(Set.of("name", "full name", "candidate name", "student full name"))
                    .description("Optional at collection stage")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Alternate Phone")
                    .fieldKey("alternatePhoneNumber")
                    .required(false)
                    .dataType("Phone")
                    .sampleValue("9827012345")
                    .aliases(Set.of("alternate mobile", "alt phone", "secondary phone"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Parent Phone")
                    .fieldKey("parentGuardianPhone")
                    .required(false)
                    .dataType("Phone")
                    .sampleValue("9826012345")
                    .aliases(Set.of("parent phone number", "guardian phone", "father mobile", "parent mobile"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Email")
                    .fieldKey("email")
                    .required(false)
                    .dataType("Email")
                    .sampleValue("rahul@example.com")
                    .aliases(Set.of("email address", "mail", "student email"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("City")
                    .fieldKey("city")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Indore")
                    .aliases(Set.of("current city", "town"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("State")
                    .fieldKey("state")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Madhya Pradesh")
                    .aliases(Set.of("current state", "province"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Country")
                    .fieldKey("country")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("India")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Address")
                    .fieldKey("address")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Vijay Nagar, Indore")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Grade")
                    .fieldKey("grade")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("12th")
                    .aliases(Set.of("class", "standard", "qualification"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Board")
                    .fieldKey("board")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("CBSE")
                    .aliases(Set.of("education board"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Stream")
                    .fieldKey("stream")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("Science")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Program")
                    .fieldKey("program")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("School of Management")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Course Type")
                    .fieldKey("courseType")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("Undergraduate")
                    .aliases(Set.of("category"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Course")
                    .fieldKey("course")
                    .required(false)
                    .dataType("Master")
                    .sampleValue("MBA Core")
                    .aliases(Set.of("course interest", "interested course"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Specialization")
                    .fieldKey("specialization")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Computer Science")
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Source")
                    .fieldKey("collectionSource")
                    .required(true)
                    .dataType("Master")
                    .sampleValue("Website")
                    .aliases(Set.of("collection source", "lead source", "source name", "source code", "original import source", "camp"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Campaign")
                    .fieldKey("collectionCampaign")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("MP School Outreach 2026")
                    .aliases(Set.of("collection campaign", "batch"))
                    .build(),
            BulkUploadFieldDefinition.builder()
                    .headerName("Remarks")
                    .fieldKey("sourceRemarks")
                    .required(false)
                    .dataType("Text")
                    .sampleValue("Interested in campus tour")
                    .aliases(Set.of("source remarks", "notes"))
                    .build()
    );

    public byte[] downloadTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Data Collection Template");
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Row header = sheet.createRow(0);
            Row sample = sheet.createRow(1);
            String firstActiveSource = "Website";
            if (leadSourceRepository != null) {
                firstActiveSource = leadSourceRepository.findAll().stream()
                        .filter(s -> s != null && !s.isDeleted() && s.isActive() && hasText(s.getName()))
                        .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                        .map(LeadSource::getName)
                        .findFirst()
                        .orElse("Website");
            }
            for (int i = 0; i < TEMPLATE_DEFINITIONS.size(); i++) {
                BulkUploadFieldDefinition def = TEMPLATE_DEFINITIONS.get(i);
                Cell c = header.createCell(i);
                c.setCellValue(def.getHeaderName() + (def.isRequired() ? " *" : ""));
                c.setCellStyle(headerStyle);

                Cell s = sample.createCell(i);
                String sampleVal = "collectionSource".equals(def.getFieldKey()) ? firstActiveSource : def.getSampleValue();
                s.setCellValue(sampleVal != null ? sampleVal : "");
                sheet.autoSizeColumn(i);
            }

            Sheet guide = workbook.createSheet("Instructions");
            guide.createRow(0).createCell(0).setCellValue("Data Center Bulk Collection Instructions");
            guide.createRow(1).createCell(0).setCellValue("1. Required columns: 'Student Phone Number *' and 'Source *'. 'Student Name' and 'Stream' are optional.");
            guide.createRow(2).createCell(0).setCellValue("2. 'Source' must match an active Source in DDS Source Master (invalid/inactive sources are rejected per row).");
            guide.createRow(3).createCell(0).setCellValue("3. All uploaded records enter STAGE 1 (COLLECTED) and are auto-distributed if Validation round-robin is enabled.");
            guide.createRow(4).createCell(0).setCellValue("4. Duplicate normalized phone numbers are automatically flagged and skipped without creating duplicates.");
            if (leadSourceRepository != null) {
                List<String> activeSources = leadSourceRepository.findAll().stream()
                        .filter(s -> s != null && !s.isDeleted() && s.isActive() && hasText(s.getName()))
                        .map(LeadSource::getName)
                        .sorted(String::compareToIgnoreCase)
                        .toList();
                if (!activeSources.isEmpty()) {
                    guide.createRow(6).createCell(0).setCellValue("Active Sources: " + String.join(", ", activeSources));
                }
            }
            guide.autoSizeColumn(0);

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate Data Center Excel template", e);
        }
    }

    @Transactional(readOnly = true)
    public DataCenterBulkImportResponse previewBulkUpload(MultipartFile file, String mappingJson)
            throws BadRequestException, UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_BULK_UPLOAD, PermissionType.DATA_CENTER_VIEW_ALL);
        return processExcelFile(file, null, null, mappingJson, true);
    }

    @Transactional
    public DataCenterBulkImportResponse executeBulkUpload(
            MultipartFile file,
            String collectionSource,
            String collectionCampaign,
            String mappingJson) throws BadRequestException, UnauthorizedException {
        accessService.getCurrentUser();
        accessService.requireAnyPermission(PermissionType.DATA_CENTER_BULK_UPLOAD, PermissionType.DATA_CENTER_VIEW_ALL);
        return processExcelFile(file, collectionSource, collectionCampaign, mappingJson, false);
    }

    @Transactional(readOnly = true)
    public PageResponseDTO<DataCenterImportBatchResponse> getImportBatches(int page, int size)
            throws UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_BULK_UPLOAD,
                PermissionType.DATA_CENTER_VIEW_AUDIT,
                PermissionType.DATA_CENTER_VIEW_ALL);

        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<DataCenterImportBatch> batchPage = accessService.isAdminOrViewAll(authorities)
                ? batchRepository.findByIsDeletedFalseOrderByCreatedAtDesc(pr)
                : batchRepository.findByUploadedByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(currentUser.getId(), pr);

        List<DataCenterImportBatchResponse> content = batchPage.getContent().stream()
                .map(b -> DataCenterImportBatchResponse.builder()
                        .id(b.getId())
                        .batchCode(b.getBatchCode())
                        .fileName(b.getFileName())
                        .collectionSource(b.getCollectionSource())
                        .collectionCampaign(b.getCollectionCampaign())
                        .uploadedByUsername(b.getUploadedByUsername())
                        .totalRows(b.getTotalRows())
                        .acceptedRows(b.getAcceptedRows())
                        .duplicateRows(b.getDuplicateRows())
                        .failedRows(b.getFailedRows())
                        .updatedRows(b.getUpdatedRows())
                        .status(b.getStatus())
                        .createdAt(b.getCreatedAt())
                        .build())
                .toList();
        return PageResponseDTO.of(content, batchPage);
    }

    @Transactional(readOnly = true)
    public String exportBatchErrorsCsv(UUID batchId) throws UnauthorizedException {
        User currentUser = accessService.getCurrentUser();
        Set<String> authorities = accessService.getCurrentEffectiveAuthorities();
        accessService.requireAnyPermission(
                PermissionType.DATA_CENTER_BULK_UPLOAD,
                PermissionType.DATA_CENTER_VIEW_AUDIT,
                PermissionType.DATA_CENTER_VIEW_ALL);

        DataCenterImportBatch batch = batchRepository.findByIdAndIsDeletedFalse(batchId)
                .orElseThrow(() -> new ResourcesNotFoundException("Import batch not found: " + batchId));

        if (!accessService.isAdminOrViewAll(authorities)
                && (batch.getUploadedByUser() == null || !batch.getUploadedByUser().getId().equals(currentUser.getId()))) {
            throw new UnauthorizedException("You can only download error reports for your own upload batches.");
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Row Number,Student Phone,Student Name,Issue Type,Details\n");
        if (batch.getErrorsJson() != null && !batch.getErrorsJson().isBlank()) {
            try {
                Map<String, Object> parsed = OBJECT_MAPPER.readValue(batch.getErrorsJson(), new TypeReference<>() {});
                Object errs = parsed.get("errors");
                if (errs instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> m) {
                            sb.append(m.get("rowNumber")).append(',')
                                    .append(csvCell(str(m.get("studentPhone")))).append(',')
                                    .append(csvCell(str(m.get("studentName")))).append(',')
                                    .append("VALIDATION_ERROR,")
                                    .append(csvCell(str(m.get("reason")))).append('\n');
                        }
                    }
                }
                Object dups = parsed.get("duplicates");
                if (dups instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> m) {
                            sb.append(m.get("rowNumber")).append(',')
                                    .append(csvCell(str(m.get("studentPhone")))).append(',')
                                    .append(csvCell(str(m.get("existingStudentName")))).append(',')
                                    .append("DUPLICATE,")
                                    .append(csvCell(str(m.get("message")))).append('\n');
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Failed to parse errorsJson for batch {}: {}", batchId, e.getMessage());
            }
        }
        return sb.toString();
    }

    private DataCenterBulkImportResponse processExcelFile(
            MultipartFile file,
            String collectionSource,
            String collectionCampaign,
            String mappingJson,
            boolean previewOnly) throws BadRequestException, UnauthorizedException {

        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please upload a non-empty Excel (.xlsx/.xls) file.");
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.xlsx";
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (!lowerName.endsWith(".xlsx") && !lowerName.endsWith(".xls")) {
            throw new BadRequestException("Unsupported file format. Only .xlsx and .xls Excel files are supported.");
        }

        User currentUser = accessService.getCurrentUser();
        String batchCode = "DC-IMP-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

        Map<String, Grade> gradeCache = buildGradeLookup();
        Map<String, Board> boardCache = buildBoardLookup();
        Map<String, Stream> streamCache = buildStreamLookup();
        Map<String, CourseType> courseTypeCache = buildCourseTypeLookup();
        Map<String, Course> courseCache = buildCourseLookup();
        Map<String, Program> programCache = buildProgramLookup();
        Map<String, LeadSource> leadSourceCache = buildLeadSourceLookup();

        List<DataCenterBulkImportResponse.RowIssue> errors = new ArrayList<>();
        List<DataCenterBulkImportResponse.DuplicateMatch> duplicates = new ArrayList<>();
        List<DataCenterBulkImportResponse.PreviewRow> previewRows = new ArrayList<>();
        List<DataCenterBulkImportResponse.ColumnMappingItem> detectedColumns = new ArrayList<>();
        int totalRows = 0;
        int acceptedRows = 0;
        int duplicateRows = 0;
        int failedRows = 0;

        DataCenterImportBatch savedBatch = null;
        if (!previewOnly) {
            savedBatch = batchRepository.save(DataCenterImportBatch.builder()
                    .batchCode(batchCode)
                    .fileName(fileName)
                    .collectionSource(trimOrNull(collectionSource))
                    .collectionCampaign(trimOrNull(collectionCampaign))
                    .uploadedByUser(currentUser)
                    .uploadedByUsername(currentUser.getUsername())
                    .status("IN_PROGRESS")
                    .mappingJson(mappingJson)
                    .build());
        }

        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("Uploaded workbook contains no sheets.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            Map<String, Integer> fieldToCol = resolveColumnMapping(headerRow, mappingJson, detectedColumns);

            Integer phoneCol = fieldToCol.get("studentPhone");
            if (phoneCol == null) {
                throw new BadRequestException("Missing required column mapping for 'Student Phone Number'.");
            }
            Integer sourceCol = fieldToCol.get("collectionSource");
            if (sourceCol == null && !hasText(collectionSource)) {
                throw new BadRequestException("Missing required column mapping for 'Source'. Please map a Source column or select a default active Source.");
            }

            List<ParsedRow> parsedRows = new ArrayList<>();
            Set<String> allNormPhones = new HashSet<>();

            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (isRowEmpty(row, fieldToCol)) {
                    continue;
                }
                totalRows++;
                String rawPhone = ExcelCellReader.readCellValue(row, phoneCol);
                String fullName = readMapped(row, fieldToCol, "fullName");
                String city = readMapped(row, fieldToCol, "city");
                String state = readMapped(row, fieldToCol, "state");
                String rowSource = readMapped(row, fieldToCol, "collectionSource");
                String effectiveSourceRaw = hasText(rowSource) ? rowSource : trimOrNull(collectionSource);

                LeadSource resolvedSource = lookupLeadSource(leadSourceCache, effectiveSourceRaw);
                if (!hasText(effectiveSourceRaw) || resolvedSource == null) {
                    failedRows++;
                    String reason = !hasText(effectiveSourceRaw)
                            ? "Source is mandatory for every row."
                            : "Invalid or inactive Source: '" + effectiveSourceRaw + "'. Must match an active Source master.";
                    errors.add(DataCenterBulkImportResponse.RowIssue.builder()
                            .rowNumber(r + 1)
                            .studentPhone(rawPhone)
                            .studentName(fullName)
                            .reason(reason)
                            .build());
                    if (previewOnly && previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(r + 1).studentPhone(rawPhone).fullName(fullName)
                                .city(city).state(state).status("ERROR").message(reason).build());
                    }
                    continue;
                }

                String normPhone = deduplicationService.normalizePhone(rawPhone);
                if (!hasText(rawPhone) || !hasText(normPhone) || normPhone.length() < 10) {
                    failedRows++;
                    String reason = !hasText(rawPhone)
                            ? "Student Phone Number is mandatory."
                            : "Invalid Student Phone Number: '" + rawPhone + "'";
                    errors.add(DataCenterBulkImportResponse.RowIssue.builder()
                            .rowNumber(r + 1)
                            .studentPhone(rawPhone)
                            .studentName(fullName)
                            .reason(reason)
                            .build());
                    if (previewOnly && previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(r + 1).studentPhone(rawPhone).fullName(fullName)
                                .city(city).state(state).status("ERROR").message(reason).build());
                    }
                    continue;
                }

                if (hasText(state) && !locationService.isValidState(state)) {
                    failedRows++;
                    String reason = "Invalid State: '" + state + "'";
                    errors.add(DataCenterBulkImportResponse.RowIssue.builder()
                            .rowNumber(r + 1).studentPhone(rawPhone).studentName(fullName).reason(reason).build());
                    if (previewOnly && previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(r + 1).studentPhone(rawPhone).normalizedPhone(normPhone)
                                .fullName(fullName).city(city).state(state).status("ERROR").message(reason).build());
                    }
                    continue;
                }
                if (hasText(state) && hasText(city) && !locationService.isValidStateAndCity(state, city)) {
                    failedRows++;
                    String reason = "City '" + city + "' does not belong to State '" + state + "'";
                    errors.add(DataCenterBulkImportResponse.RowIssue.builder()
                            .rowNumber(r + 1).studentPhone(rawPhone).studentName(fullName).reason(reason).build());
                    if (previewOnly && previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(r + 1).studentPhone(rawPhone).normalizedPhone(normPhone)
                                .fullName(fullName).city(city).state(state).status("ERROR").message(reason).build());
                    }
                    continue;
                }

                allNormPhones.add(normPhone);
                parsedRows.add(new ParsedRow(r + 1, row, rawPhone.trim(), normPhone, fullName, city, state, resolvedSource));
            }

            Map<String, DataCenterRecord> existingByPhone = new HashMap<>();
            if (!allNormPhones.isEmpty()) {
                for (DataCenterRecord existing : recordRepository.findByNormalizedPhoneInAndIsDeletedFalse(allNormPhones)) {
                    existingByPhone.put(existing.getNormalizedPhone(), existing);
                }
            }

            Set<String> seenInFile = new HashSet<>();
            LocalDateTime now = LocalDateTime.now();

            for (ParsedRow pr : parsedRows) {
                DataCenterRecord dbMatch = existingByPhone.get(pr.normPhone);
                boolean dupInFile = !seenInFile.add(pr.normPhone);
                if (dbMatch != null || dupInFile) {
                    duplicateRows++;
                    String msg = dbMatch != null
                            ? "Duplicate normalized phone already exists in Data Center (" + dbMatch.getRecordCode()
                                    + " • " + dbMatch.getCurrentStage().name() + ")"
                            : "Duplicate normalized phone repeated inside this Excel file.";
                    duplicates.add(DataCenterBulkImportResponse.DuplicateMatch.builder()
                            .rowNumber(pr.rowNum)
                            .studentPhone(pr.rawPhone)
                            .normalizedPhone(pr.normPhone)
                            .existingRecordId(dbMatch != null ? dbMatch.getId() : null)
                            .existingRecordCode(dbMatch != null ? dbMatch.getRecordCode() : null)
                            .existingStage(dbMatch != null ? dbMatch.getCurrentStage().name() : null)
                            .existingStudentName(dbMatch != null ? dbMatch.getFullName() : pr.fullName)
                            .message(msg)
                            .build());
                    if (previewOnly && previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(pr.rowNum).studentPhone(pr.rawPhone).normalizedPhone(pr.normPhone)
                                .fullName(pr.fullName).city(pr.city).state(pr.state)
                                .status("DUPLICATE").message(msg).build());
                    }
                    continue;
                }

                acceptedRows++;
                if (previewOnly) {
                    if (previewRows.size() < 200) {
                        previewRows.add(DataCenterBulkImportResponse.PreviewRow.builder()
                                .rowNumber(pr.rowNum).studentPhone(pr.rawPhone).normalizedPhone(pr.normPhone)
                                .fullName(pr.fullName).city(pr.city).state(pr.state)
                                .status("VALID").message("Ready for Collected stage import").build());
                    }
                    continue;
                }

                Grade grade = lookup(gradeCache, readMapped(pr.row, fieldToCol, "grade"));
                Board board = lookup(boardCache, readMapped(pr.row, fieldToCol, "board"));
                Stream stream = lookup(streamCache, readMapped(pr.row, fieldToCol, "stream"));
                CourseType courseType = lookup(courseTypeCache, readMapped(pr.row, fieldToCol, "courseType"));
                Course course = lookup(courseCache, readMapped(pr.row, fieldToCol, "course"));
                Program program = lookup(programCache, readMapped(pr.row, fieldToCol, "program"));

                String rowCampaign = readMapped(pr.row, fieldToCol, "collectionCampaign");
                String effectiveCampaign = hasText(rowCampaign) ? rowCampaign : trimOrNull(collectionCampaign);

                DataCenterRecord entity = DataCenterRecord.builder()
                        .recordCode(recordService.generateUniqueRecordCode())
                        .fullName(trimOrNull(pr.fullName))
                        .studentPhone(pr.rawPhone)
                        .normalizedPhone(pr.normPhone)
                        .originalCollectedPhone(pr.rawPhone)
                        .phoneOwnershipType(DataCenterPhoneOwnership.UNKNOWN)
                        .alternatePhoneNumber(readMapped(pr.row, fieldToCol, "alternatePhoneNumber"))
                        .parentGuardianPhone(readMapped(pr.row, fieldToCol, "parentGuardianPhone"))
                        .email(readMapped(pr.row, fieldToCol, "email"))
                        .city(trimOrNull(pr.city))
                        .state(trimOrNull(pr.state))
                        .country(readMapped(pr.row, fieldToCol, "country"))
                        .address(readMapped(pr.row, fieldToCol, "address"))
                        .grade(grade)
                        .board(board)
                        .stream(stream)
                        .courseType(courseType != null ? courseType : (course != null ? course.getCourseType() : null))
                        .course(course)
                        .program(program)
                        .specialization(readMapped(pr.row, fieldToCol, "specialization"))
                        .source(pr.resolvedSource)
                        .collectionSource(pr.resolvedSource.getName())
                        .originalImportSource(pr.resolvedSource.getName())
                        .collectionCampaign(effectiveCampaign)
                        .sourceRemarks(readMapped(pr.row, fieldToCol, "sourceRemarks"))
                        .importBatch(savedBatch)
                        .collectedByUser(currentUser)
                        .collectedAt(now)
                        .currentAssignedUser(null)
                        .currentStage(DataCenterStage.COLLECTED)
                        .validationStatus(DataCenterValidationStatus.PENDING)
                        .communityStatus(DataCenterCommunityStatus.NOT_STARTED)
                        .build();
                if (program != null) {
                    entity.getPrograms().add(program);
                }
                entity.setCreatedBy(currentUser.getUsername());
                entity.setUpdatedBy(currentUser.getUsername());

                DataCenterRecord savedRec = recordRepository.save(entity);
                existingByPhone.put(pr.normPhone, savedRec);
                recordService.recordStageHistory(savedRec, null, DataCenterStage.COLLECTED,
                        null, DataCenterValidationStatus.PENDING,
                        null, DataCenterCommunityStatus.NOT_STARTED,
                        "Bulk Excel Import", "Batch " + batchCode, currentUser);
                recordService.recordAudit(savedRec, DataCenterAuditActionType.BULK_IMPORTED, currentUser, null,
                        "Imported in batch " + batchCode + " (Row " + pr.rowNum + ")");
                if (distributionService != null) {
                    distributionService.distributeForValidationIfEnabled(savedRec, "BULK_IMPORT", currentUser);
                }
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception e) {
            throw new BadRequestException("Failed to read Excel file: " + e.getMessage());
        }

        if (!previewOnly && savedBatch != null) {
            savedBatch.setTotalRows(totalRows);
            savedBatch.setAcceptedRows(acceptedRows);
            savedBatch.setDuplicateRows(duplicateRows);
            savedBatch.setFailedRows(failedRows);
            savedBatch.setStatus("COMPLETED");
            try {
                Map<String, Object> issueMap = new LinkedHashMap<>();
                issueMap.put("errors", errors);
                issueMap.put("duplicates", duplicates);
                savedBatch.setErrorsJson(OBJECT_MAPPER.writeValueAsString(issueMap));
            } catch (Exception ignored) {
            }
            savedBatch = batchRepository.save(savedBatch);
        }

        return DataCenterBulkImportResponse.builder()
                .batchId(savedBatch != null ? savedBatch.getId() : null)
                .batchCode(batchCode)
                .fileName(fileName)
                .status(previewOnly ? "PREVIEW" : "COMPLETED")
                .totalRows(totalRows)
                .acceptedRows(acceptedRows)
                .duplicateRows(duplicateRows)
                .failedRows(failedRows)
                .updatedRows(0)
                .uploadedAt(LocalDateTime.now())
                .uploadedBy(currentUser.getUsername())
                .errors(errors)
                .duplicates(duplicates)
                .previewRows(previewRows)
                .detectedColumns(detectedColumns)
                .build();
    }

    private Map<String, Integer> resolveColumnMapping(
            Row headerRow,
            String mappingJson,
            List<DataCenterBulkImportResponse.ColumnMappingItem> detectedColumns) throws BadRequestException {

        if (headerRow == null) {
            throw new BadRequestException("Header row is missing in the uploaded Excel sheet.");
        }

        Map<String, String> explicitHeaderToField = new HashMap<>();
        if (hasText(mappingJson)) {
            try {
                Map<String, String> raw = OBJECT_MAPPER.readValue(mappingJson, new TypeReference<>() {});
                raw.forEach((k, v) -> {
                    if (hasText(k) && hasText(v)) {
                        explicitHeaderToField.put(k.trim().toLowerCase(Locale.ROOT), v.trim());
                    }
                });
            } catch (Exception e) {
                throw new BadRequestException("Invalid column mapping configuration.");
            }
        }

        if (!explicitHeaderToField.isEmpty()) {
            Map<String, Integer> mapped = new LinkedHashMap<>();
            for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                String rawHeader = ExcelCellReader.readCellValue(headerRow, c);
                if (!hasText(rawHeader)) continue;
                String fieldKey = explicitHeaderToField.get(rawHeader.toLowerCase(Locale.ROOT));
                if (fieldKey == null) {
                    fieldKey = explicitHeaderToField.get(String.valueOf(c));
                }
                if (hasText(fieldKey) && !"IGNORE".equalsIgnoreCase(fieldKey)) {
                    mapped.put(fieldKey, c);
                }
                detectedColumns.add(DataCenterBulkImportResponse.ColumnMappingItem.builder()
                        .columnIndex(c).excelHeader(rawHeader).mappedField(fieldKey).build());
            }
            return mapped;
        }

        BulkUploadHeaderMappingResult parsed = BulkUploadHeaderParser.parseHeaders(
                headerRow, FIELD_DEFINITIONS, "Data Collection", BulkUploadHeaderParser.DEFAULT_METADATA_ALIASES, null);
        parsed.getColIndexToRawHeader().forEach((idx, rawHeader) -> {
            BulkUploadFieldDefinition def = parsed.getColIndexToDefinition().get(idx);
            detectedColumns.add(DataCenterBulkImportResponse.ColumnMappingItem.builder()
                    .columnIndex(idx)
                    .excelHeader(rawHeader)
                    .mappedField(def != null ? def.getFieldKey() : null)
                    .build());
        });
        return parsed.getFieldToColIndex();
    }

    private boolean isRowEmpty(Row row, Map<String, Integer> fieldToCol) {
        if (row == null) return true;
        for (Integer idx : fieldToCol.values()) {
            String val = ExcelCellReader.readCellValue(row, idx);
            if (hasText(val)) return false;
        }
        return true;
    }

    private String readMapped(Row row, Map<String, Integer> fieldToCol, String key) {
        Integer idx = fieldToCol.get(key);
        return idx != null ? trimOrNull(ExcelCellReader.readCellValue(row, idx)) : null;
    }

    private Map<String, Grade> buildGradeLookup() {
        Map<String, Grade> m = new HashMap<>();
        for (Grade g : gradeRepository.findAll()) {
            if (g != null && !g.isDeleted() && g.isActive()) {
                if (hasText(g.getName())) m.put(normKey(g.getName()), g);
                if (hasText(g.getCode())) m.put(normKey(g.getCode()), g);
            }
        }
        return m;
    }

    private Map<String, Board> buildBoardLookup() {
        Map<String, Board> m = new HashMap<>();
        for (Board b : boardRepository.findAll()) {
            if (b != null && !b.isDeleted() && b.isActive()) {
                if (hasText(b.getName())) m.put(normKey(b.getName()), b);
                if (hasText(b.getCode())) m.put(normKey(b.getCode()), b);
            }
        }
        return m;
    }

    private Map<String, Stream> buildStreamLookup() {
        Map<String, Stream> m = new HashMap<>();
        for (Stream s : streamRepository.findAll()) {
            if (s != null && !s.isDeleted() && s.isActive()) {
                if (hasText(s.getName())) m.put(normKey(s.getName()), s);
                if (hasText(s.getCode())) m.put(normKey(s.getCode()), s);
            }
        }
        return m;
    }

    private Map<String, CourseType> buildCourseTypeLookup() {
        Map<String, CourseType> m = new HashMap<>();
        for (CourseType ct : courseTypeRepository.findAll()) {
            if (ct != null && !ct.isDeleted()) {
                if (hasText(ct.getName())) m.put(normKey(ct.getName()), ct);
            }
        }
        return m;
    }

    private Map<String, Course> buildCourseLookup() {
        Map<String, Course> m = new HashMap<>();
        for (Course c : courseRepository.findAllByIsDeletedFalse()) {
            if (c != null && c.isActive()) {
                if (hasText(c.getCourseName())) m.put(normKey(c.getCourseName()), c);
                if (hasText(c.getCourseCode())) m.put(normKey(c.getCourseCode()), c);
            }
        }
        return m;
    }

    private Map<String, Program> buildProgramLookup() {
        Map<String, Program> m = new HashMap<>();
        for (Program p : programRepository.findByIsDeletedFalseOrderByNameAsc()) {
            if (p != null && p.isActive()) {
                if (hasText(p.getName())) m.put(normKey(p.getName()), p);
                if (hasText(p.getCode())) m.put(normKey(p.getCode()), p);
            }
        }
        return m;
    }

    private Map<String, LeadSource> buildLeadSourceLookup() {
        Map<String, LeadSource> m = new HashMap<>();
        if (leadSourceRepository == null) {
            return m;
        }
        for (LeadSource ls : leadSourceRepository.findAll()) {
            if (ls != null && !ls.isDeleted() && ls.isActive()) {
                if (hasText(ls.getName())) {
                    m.put(ls.getName().trim().toLowerCase(Locale.ROOT), ls);
                    m.put(normKey(ls.getName()), ls);
                }
                if (hasText(ls.getCode())) {
                    m.put(ls.getCode().trim().toLowerCase(Locale.ROOT), ls);
                    m.put(normKey(ls.getCode()), ls);
                }
            }
        }
        return m;
    }

    private LeadSource lookupLeadSource(Map<String, LeadSource> map, String raw) {
        if (!hasText(raw)) return null;
        LeadSource exact = map.get(raw.trim().toLowerCase(Locale.ROOT));
        if (exact != null) return exact;
        return map.get(normKey(raw));
    }

    private <T> T lookup(Map<String, T> map, String raw) {
        if (!hasText(raw)) return null;
        return map.get(normKey(raw));
    }

    private String normKey(String raw) {
        return BulkUploadHeaderNormalizer.normalizeAlphanumericOnly(raw);
    }

    private boolean hasText(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private String trimOrNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private String str(Object obj) {
        return obj != null ? obj.toString() : "";
    }

    private String csvCell(String val) {
        if (val == null) return "";
        String safe = val;
        if (!safe.isEmpty() && (safe.charAt(0) == '=' || safe.charAt(0) == '+' || safe.charAt(0) == '-' || safe.charAt(0) == '@')) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private record ParsedRow(int rowNum, Row row, String rawPhone, String normPhone, String fullName, String city, String state, LeadSource resolvedSource) {}
}
