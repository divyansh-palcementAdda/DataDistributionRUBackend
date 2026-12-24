package com.app.datadistribution.service.impl;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.dto.whatsapp.CourseWhatsAppBulkErrorDTO;
import com.app.datadistribution.dto.whatsapp.CourseWhatsAppBulkUploadResponse;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseWhatsAppMessage;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.exception.ResourcesNotFoundException;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseWhatsAppMessageRepository;
import com.app.datadistribution.repository.ProgramRepository;
import com.app.datadistribution.service.interfaces.ICourseWhatsAppBulkImportService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CourseWhatsAppBulkImportServiceImpl implements ICourseWhatsAppBulkImportService {

    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L;
    private static final long ERROR_FILE_TTL_HOURS = 2L;
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*\\}\\}");
    private static final Set<String> VALID_NORMALIZED_PLACEHOLDERS = Set.of(
            "studentname", "leadname", "leadfullname", "fullname", "student",
            "coursename", "course",
            "programname", "program", "courseprogram", "leadprogram",
            "coursefees", "fees", "fee", "coursefee",
            "courseduration", "duration",
            "academiccounselorname", "academiccounsellorname", "counselorname", "counsellorname",
            "assignedcounselor", "assignedcounsellor", "leadassignedto", "assigneduser", "assignedusername",
            "registrationformlink", "registrationlink", "reglink", "formlink"
    );

    private final CourseRepository courseRepository;
    private final ProgramRepository programRepository;
    private final CourseWhatsAppMessageRepository messageRepository;

    private final ConcurrentHashMap<UUID, StoredErrorFile> errorFileCache = new ConcurrentHashMap<>();

    @Override
    @Transactional
    public CourseWhatsAppBulkUploadResponse importExcel(MultipartFile file) throws BadRequestException {
        validateUploadedFile(file);

        List<Program> activePrograms = programRepository.findByIsDeletedFalseOrderByNameAsc();
        Map<String, Program> programByNormalizedName = buildProgramLookupMap(activePrograms);

        List<Course> activeCourses = courseRepository.findActiveCoursesWithProgramsAndType();
        if (activeCourses.isEmpty()) {
            activeCourses = courseRepository.findAllByIsDeletedFalse();
        }
        Map<String, Course> courseByNormalizedName = buildCourseNameLookupMap(activeCourses);
        Map<String, Course> courseByNormalizedCode = buildCourseCodeLookupMap(activeCourses);

        int totalRows = 0;
        int importedCount = 0;
        int updatedCount = 0;
        int failedCount = 0;
        int duplicateCount = 0;
        int mappingErrorCount = 0;
        List<CourseWhatsAppBulkErrorDTO> errors = new ArrayList<>();
        Map<String, Integer> seenCourseMessageTypes = new LinkedHashMap<>();

        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("Uploaded Excel file contains no sheets.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                throw new BadRequestException("Uploaded Excel sheet is empty.");
            }

            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow == null) {
                throw new BadRequestException("Header row is missing in the uploaded Excel file.");
            }

            HeaderIndices indices = resolveHeaderIndices(headerRow);
            DataFormatter formatter = new DataFormatter();

            for (int rowIdx = sheet.getFirstRowNum() + 1; rowIdx <= sheet.getLastRowNum(); rowIdx++) {
                Row row = sheet.getRow(rowIdx);
                if (isRowEmpty(row, formatter)) {
                    continue;
                }

                totalRows++;
                int excelRowNumber = rowIdx + 1;
                String rawProgram = readCellValue(row.getCell(indices.programIdx), formatter);
                String rawCourse = readCellValue(row.getCell(indices.courseIdx), formatter);
                String rawMessage = readCellValue(row.getCell(indices.messageIdx), formatter);
                String rawMessageType = indices.messageTypeIdx >= 0
                        ? readCellValue(row.getCell(indices.messageTypeIdx), formatter)
                        : null;

                if (isBlank(rawProgram)) {
                    failedCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, rawMessageType,
                            "VALIDATION_ERROR", "Missing required 'Programs' value."));
                    continue;
                }
                if (isBlank(rawCourse)) {
                    failedCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, rawMessageType,
                            "VALIDATION_ERROR", "Missing required 'Course Name' value."));
                    continue;
                }
                if (isBlank(rawMessage)) {
                    failedCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, rawMessageType,
                            "VALIDATION_ERROR", "Missing required 'Message' content."));
                    continue;
                }

                WhatsAppMessageType messageType;
                if (isBlank(rawMessageType)) {
                    messageType = WhatsAppMessageType.COURSE_INTRODUCTION;
                } else {
                    Optional<WhatsAppMessageType> parsedType = WhatsAppMessageType.fromString(rawMessageType);
                    if (parsedType.isEmpty()) {
                        failedCount++;
                        errors.add(buildError(excelRowNumber, rawProgram, rawCourse, rawMessageType,
                                "VALIDATION_ERROR", "Unsupported Message Type: '" + rawMessageType + "'."));
                        continue;
                    }
                    messageType = parsedType.get();
                }

                String unsupportedPlaceholder = findUnsupportedPlaceholder(rawMessage);
                if (unsupportedPlaceholder != null) {
                    failedCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, messageType.name(),
                            "VALIDATION_ERROR", "Unsupported placeholder {{" + unsupportedPlaceholder + "}} in message."));
                    continue;
                }

                Program matchedProgram = matchProgram(rawProgram, programByNormalizedName);
                if (matchedProgram == null) {
                    failedCount++;
                    mappingErrorCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, messageType.name(),
                            "COURSE_MAPPING_ERROR", "Program '" + rawProgram + "' not found in Program Master."));
                    continue;
                }

                Course matchedCourse = matchCourse(rawCourse, courseByNormalizedName, courseByNormalizedCode);
                if (matchedCourse == null) {
                    failedCount++;
                    mappingErrorCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, messageType.name(),
                            "COURSE_MAPPING_ERROR", "Course '" + rawCourse + "' not found in existing Course Master."));
                    continue;
                }

                if (!isCourseCompatibleWithProgram(matchedCourse, matchedProgram)) {
                    failedCount++;
                    mappingErrorCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, messageType.name(),
                            "COURSE_MAPPING_ERROR", "Course '" + matchedCourse.getCourseName()
                                    + "' does not belong to Program '" + matchedProgram.getName() + "'."));
                    continue;
                }

                String dedupKey = matchedCourse.getId() + "|" + messageType.name();
                Integer firstRow = seenCourseMessageTypes.get(dedupKey);
                if (firstRow != null) {
                    failedCount++;
                    duplicateCount++;
                    errors.add(buildError(excelRowNumber, rawProgram, rawCourse, messageType.name(),
                            "DUPLICATE_ROW", "Duplicate course and message type in Excel file (first seen at row " + firstRow + ")."));
                    continue;
                }
                seenCourseMessageTypes.put(dedupKey, excelRowNumber);

                Optional<CourseWhatsAppMessage> existingOpt =
                        messageRepository.findByCourseIdAndMessageType(matchedCourse.getId(), messageType);
                boolean isUpdate = existingOpt.isPresent() && !existingOpt.get().isDeleted();

                CourseWhatsAppMessage entity = existingOpt.orElseGet(CourseWhatsAppMessage::new);
                entity.setDeleted(false);
                entity.setTemplateScope(WhatsAppTemplateScope.COURSE);
                entity.setScopeKey(matchedCourse.getId().toString().toLowerCase(Locale.ROOT));
                entity.setCourse(matchedCourse);
                entity.setProgram(matchedProgram);
                entity.setMessageType(messageType);
                entity.setTitle(matchedCourse.getCourseName() + " - " + messageType.getDisplayName());
                entity.setMessageBody(rawMessage.trim());
                entity.setEnabled(true);
                messageRepository.save(entity);

                if (isUpdate) {
                    updatedCount++;
                } else {
                    importedCount++;
                }
            }

            if (totalRows == 0) {
                throw new BadRequestException("Uploaded Excel file has headers but contains no data rows.");
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to parse Course WhatsApp Excel file", ex);
            throw new BadRequestException("Failed to read Excel file: " + ex.getMessage());
        }

        UUID importId = UUID.randomUUID();
        boolean errorReportAvailable = false;
        if (!errors.isEmpty()) {
            byte[] errorExcel = generateErrorWorkbook(errors);
            cleanupExpiredErrorFiles();
            errorFileCache.put(importId, new StoredErrorFile(errorExcel, Instant.now().plus(ERROR_FILE_TTL_HOURS, ChronoUnit.HOURS)));
            errorReportAvailable = true;
        }

        log.info("Course WhatsApp bulk import completed: importId={}, total={}, imported={}, updated={}, failed={}, duplicates={}, mappingErrors={}",
                importId, totalRows, importedCount, updatedCount, failedCount, duplicateCount, mappingErrorCount);

        return CourseWhatsAppBulkUploadResponse.builder()
                .importId(importId)
                .fileName(file.getOriginalFilename())
                .totalRows(totalRows)
                .importedCount(importedCount)
                .updatedCount(updatedCount)
                .failedCount(failedCount)
                .duplicateCount(duplicateCount)
                .mappingErrorCount(mappingErrorCount)
                .errorReportAvailable(errorReportAvailable)
                .errors(errors)
                .build();
    }

    @Override
    public byte[] generateTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Course WhatsApp Messages");
            CellStyle headerStyle = createHeaderStyle(workbook, IndexedColors.DARK_GREEN.getIndex());

            String[] headers = {"Programs", "Course Name", "Message", "Message Type"};
            Row headerRow = sheet.createRow(0);
            headerRow.setHeightInPoints(22);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            List<Course> sampleCourses = courseRepository.findActiveCoursesWithProgramsAndType();
            int rowIdx = 1;
            int maxSamples = Math.min(3, sampleCourses.size());
            for (int i = 0; i < maxSamples; i++) {
                Course course = sampleCourses.get(i);
                String programName = (course.getPrograms() != null && !course.getPrograms().isEmpty())
                        ? course.getPrograms().iterator().next().getName()
                        : "Undergraduate Program";
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue(programName);
                row.createCell(1).setCellValue(course.getCourseName());
                row.createCell(2).setCellValue(
                        "Hello {{studentName}}, thank you for inquiring about {{courseName}} under {{programName}}. "
                                + "Duration: {{courseDuration}}, Fees: {{courseFees}}. "
                                + "Reach out to {{academicCounselorName}} for guidance.");
                row.createCell(3).setCellValue("COURSE_INTRODUCTION");
            }
            if (maxSamples == 0) {
                Row row = sheet.createRow(1);
                row.createCell(0).setCellValue("Example Program");
                row.createCell(1).setCellValue("Example Course");
                row.createCell(2).setCellValue(
                        "Hello {{studentName}}, thank you for your interest in {{courseName}} ({{programName}}). "
                                + "Fees: {{courseFees}}, Duration: {{courseDuration}}. Counselor: {{academicCounselorName}}");
                row.createCell(3).setCellValue("COURSE_INTRODUCTION");
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.min(Math.max(sheet.getColumnWidth(i) + 1200, 5000), 18000));
            }

            Sheet guideSheet = workbook.createSheet("Instructions");
            String[] lines = {
                    "COURSE WHATSAPP MESSAGE BULK IMPORT - INSTRUCTIONS",
                    "",
                    "1. Required Columns:",
                    "   - Programs: Must match an existing Program in Program Master.",
                    "   - Course Name: Must match an existing Course Name (or Course Code) in Course Master belonging to the specified Program.",
                    "   - Message: WhatsApp message template body.",
                    "2. Optional Column:",
                    "   - Message Type: Defaults to COURSE_INTRODUCTION when omitted or blank.",
                    "     Supported values: COURSE_INTRODUCTION, INITIAL_FOLLOWUP, FOLLOWUP_1, FOLLOWUP_2, FOLLOWUP_3,",
                    "     REGISTRATION_MESSAGE, REGISTRATION_FORM_MESSAGE, REGISTERED_MESSAGE, OTHER",
                    "3. Supported Placeholders:",
                    "   {{studentName}}, {{courseName}}, {{programName}}, {{courseFees}}, {{courseDuration}}, {{academicCounselorName}}, {{registrationFormLink}}",
                    "4. Note: Bulk import updates/creates WhatsApp message templates only. It never creates new Courses or Programs."
            };
            for (int i = 0; i < lines.length; i++) {
                guideSheet.createRow(i).createCell(0).setCellValue(lines[i]);
            }
            guideSheet.autoSizeColumn(0);

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Course WhatsApp bulk import template", ex);
            throw new RuntimeException("Failed to generate Excel template", ex);
        }
    }

    @Override
    public byte[] getErrorFile(UUID importId) {
        cleanupExpiredErrorFiles();
        StoredErrorFile stored = errorFileCache.get(importId);
        if (stored == null || stored.expiresAt().isBefore(Instant.now())) {
            throw new ResourcesNotFoundException("Error report not found or expired for import ID: " + importId);
        }
        return stored.bytes();
    }

    private void validateUploadedFile(MultipartFile file) throws BadRequestException {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded Excel file is empty.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BadRequestException("File size exceeds maximum limit of 10 MB.");
        }
        String name = file.getOriginalFilename();
        String lower = name != null ? name.toLowerCase(Locale.ROOT) : "";
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
            throw new BadRequestException("Unsupported file format. Please upload an .xlsx or .xls Excel file.");
        }
    }

    private HeaderIndices resolveHeaderIndices(Row headerRow) throws BadRequestException {
        DataFormatter formatter = new DataFormatter();
        int programIdx = -1;
        int courseIdx = -1;
        int messageIdx = -1;
        int messageTypeIdx = -1;

        for (int c = headerRow.getFirstCellNum(); c < headerRow.getLastCellNum(); c++) {
            if (c < 0) continue;
            String header = normalizeText(formatter.formatCellValue(headerRow.getCell(c)));
            if (header.isEmpty()) continue;

            if (header.equals("programs") || header.equals("program") || header.equals("program name")) {
                programIdx = c;
            } else if (header.equals("course name") || header.equals("course") || header.equals("courses")) {
                courseIdx = c;
            } else if (header.equals("message") || header.equals("message body") || header.equals("whatsapp message")) {
                messageIdx = c;
            } else if (header.equals("message type") || header.equals("type")) {
                messageTypeIdx = c;
            }
        }

        List<String> missingHeaders = new ArrayList<>();
        if (programIdx < 0) missingHeaders.add("Programs");
        if (courseIdx < 0) missingHeaders.add("Course Name");
        if (messageIdx < 0) missingHeaders.add("Message");

        if (!missingHeaders.isEmpty()) {
            throw new BadRequestException("Missing required Excel column header(s): " + String.join(", ", missingHeaders));
        }

        return new HeaderIndices(programIdx, courseIdx, messageIdx, messageTypeIdx);
    }

    private Map<String, Program> buildProgramLookupMap(List<Program> programs) {
        Map<String, Program> map = new HashMap<>();
        for (Program p : programs) {
            if (p.getName() != null) {
                map.putIfAbsent(normalizeText(p.getName()), p);
            }
            if (p.getCode() != null) {
                map.putIfAbsent(normalizeText(p.getCode()), p);
            }
        }
        return map;
    }

    private Map<String, Course> buildCourseNameLookupMap(List<Course> courses) {
        Map<String, Course> map = new HashMap<>();
        for (Course c : courses) {
            if (c.getCourseName() != null) {
                map.putIfAbsent(normalizeText(c.getCourseName()), c);
            }
        }
        return map;
    }

    private Map<String, Course> buildCourseCodeLookupMap(List<Course> courses) {
        Map<String, Course> map = new HashMap<>();
        for (Course c : courses) {
            if (c.getCourseCode() != null) {
                map.putIfAbsent(normalizeText(c.getCourseCode()), c);
            }
        }
        return map;
    }

    private Program matchProgram(String rawProgram, Map<String, Program> programMap) {
        return programMap.get(normalizeText(rawProgram));
    }

    private Course matchCourse(String rawCourse, Map<String, Course> byName, Map<String, Course> byCode) {
        String key = normalizeText(rawCourse);
        Course found = byName.get(key);
        return found != null ? found : byCode.get(key);
    }

    private boolean isCourseCompatibleWithProgram(Course course, Program program) {
        if (course.getPrograms() == null || course.getPrograms().isEmpty()) {
            return programRepository.isCourseMappedToProgram(program.getId(), course.getId())
                    || program.getCourses() == null
                    || program.getCourses().isEmpty();
        }
        return course.getPrograms().stream().anyMatch(p -> p.getId().equals(program.getId()));
    }

    private String findUnsupportedPlaceholder(String messageBody) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(messageBody);
        while (matcher.find()) {
            String rawKey = matcher.group(1);
            String normalized = rawKey.trim().toLowerCase(Locale.ROOT).replace("_", "").replace(".", "");
            if (!VALID_NORMALIZED_PLACEHOLDERS.contains(normalized)) {
                return rawKey;
            }
        }
        return null;
    }

    private byte[] generateErrorWorkbook(List<CourseWhatsAppBulkErrorDTO> errors) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Import Errors");
            CellStyle headerStyle = createHeaderStyle(workbook, IndexedColors.RED.getIndex());

            String[] headers = {"Row Number", "Programs", "Course Name", "Message Type", "Error Type", "Reason"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (CourseWhatsAppBulkErrorDTO err : errors) {
                Row row = sheet.createRow(r++);
                row.createCell(0).setCellValue(err.getRowNumber());
                row.createCell(1).setCellValue(err.getProgramName() != null ? err.getProgramName() : "");
                row.createCell(2).setCellValue(err.getCourseName() != null ? err.getCourseName() : "");
                row.createCell(3).setCellValue(err.getMessageType() != null ? err.getMessageType() : "");
                row.createCell(4).setCellValue(err.getErrorType() != null ? err.getErrorType() : "");
                row.createCell(5).setCellValue(err.getReason() != null ? err.getReason() : "");
            }
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception ex) {
            log.error("Failed to generate Course WhatsApp error workbook", ex);
            return new byte[0];
        }
    }

    private CellStyle createHeaderStyle(Workbook workbook, short colorIdx) {
        CellStyle style = workbook.createCellStyle();
        style.setFillForegroundColor(colorIdx);
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        Font font = workbook.createFont();
        font.setColor(IndexedColors.WHITE.getIndex());
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void cleanupExpiredErrorFiles() {
        Instant now = Instant.now();
        errorFileCache.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
    }

    private boolean isRowEmpty(Row row, DataFormatter formatter) {
        if (row == null) return true;
        for (int c = row.getFirstCellNum(); c < row.getLastCellNum(); c++) {
            if (c < 0) continue;
            Cell cell = row.getCell(c);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String value = formatter.formatCellValue(cell);
                if (value != null && !value.trim().isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    private String readCellValue(Cell cell, DataFormatter formatter) {
        if (cell == null) return null;
        String val = formatter.formatCellValue(cell);
        return val != null ? val.trim() : null;
    }

    private String normalizeText(String s) {
        if (s == null) return "";
        return s.replaceAll("[*]+", "")
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private CourseWhatsAppBulkErrorDTO buildError(
            int rowNumber,
            String programName,
            String courseName,
            String messageType,
            String errorType,
            String reason) {
        return CourseWhatsAppBulkErrorDTO.builder()
                .rowNumber(rowNumber)
                .programName(programName)
                .courseName(courseName)
                .messageType(messageType)
                .errorType(errorType)
                .reason(reason)
                .build();
    }

    private record HeaderIndices(int programIdx, int courseIdx, int messageIdx, int messageTypeIdx) {}

    private record StoredErrorFile(byte[] bytes, Instant expiresAt) {}
}
