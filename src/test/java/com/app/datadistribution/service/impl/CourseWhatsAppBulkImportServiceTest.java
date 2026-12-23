package com.app.datadistribution.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import com.app.datadistribution.dto.whatsapp.CourseWhatsAppBulkUploadResponse;
import com.app.datadistribution.entity.Course;
import com.app.datadistribution.entity.CourseWhatsAppMessage;
import com.app.datadistribution.entity.Program;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.exception.BadRequestException;
import com.app.datadistribution.repository.CourseRepository;
import com.app.datadistribution.repository.CourseWhatsAppMessageRepository;
import com.app.datadistribution.repository.ProgramRepository;

@ExtendWith(MockitoExtension.class)
class CourseWhatsAppBulkImportServiceTest {

    @Mock
    private CourseRepository courseRepository;

    @Mock
    private ProgramRepository programRepository;

    @Mock
    private CourseWhatsAppMessageRepository messageRepository;

    @InjectMocks
    private CourseWhatsAppBulkImportServiceImpl bulkImportService;

    private Program ugProgram;
    private Program pgProgram;
    private Course bbaCourse;
    private Course mbaCourse;

    @BeforeEach
    void setUp() {
        ugProgram = Program.builder().name("Undergraduate Program").code("UG").build();
        ugProgram.setId(UUID.randomUUID());

        pgProgram = Program.builder().name("Postgraduate Program").code("PG").build();
        pgProgram.setId(UUID.randomUUID());

        bbaCourse = Course.builder()
                .courseName("Bachelor of Business Administration")
                .courseCode("BBA")
                .duration(3)
                .durationUnit("Years")
                .fees(75000.0)
                .programs(new HashSet<>(Set.of(ugProgram)))
                .build();
        bbaCourse.setId(UUID.randomUUID());

        mbaCourse = Course.builder()
                .courseName("Master of Business Administration")
                .courseCode("MBA")
                .duration(2)
                .durationUnit("Years")
                .fees(140000.0)
                .programs(new HashSet<>(Set.of(pgProgram)))
                .build();
        mbaCourse.setId(UUID.randomUUID());
    }

    @Test
    void importExcel_ShouldImportAndUpdateExistingCoursesWithoutCreatingCourses() throws Exception {
        when(programRepository.findByIsDeletedFalseOrderByNameAsc()).thenReturn(List.of(ugProgram, pgProgram));
        when(courseRepository.findActiveCoursesWithProgramsAndType()).thenReturn(List.of(bbaCourse, mbaCourse));

        CourseWhatsAppMessage existingMba = CourseWhatsAppMessage.builder()
                .course(mbaCourse)
                .program(pgProgram)
                .messageType(WhatsAppMessageType.COURSE_INTRODUCTION)
                .messageBody("Old MBA text")
                .enabled(true)
                .build();

        when(messageRepository.findByCourseIdAndMessageType(bbaCourse.getId(), WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(Optional.empty());
        when(messageRepository.findByCourseIdAndMessageType(mbaCourse.getId(), WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(Optional.of(existingMba));
        when(messageRepository.save(any(CourseWhatsAppMessage.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        byte[] workbookBytes = buildExcel(
                new String[]{"Programs", "Course Name", "Message"},
                new String[][]{
                        {"Undergraduate Program", "Bachelor of Business Administration", "Hello {{studentName}}, welcome to {{courseName}} ({{courseFees}})."},
                        {"Postgraduate Program", "Master of Business Administration", "Hi {{studentName}}, explore {{courseName}} under {{programName}}."}
                });

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "course_messages.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbookBytes);

        CourseWhatsAppBulkUploadResponse response = bulkImportService.importExcel(file);

        assertEquals(2, response.getTotalRows());
        assertEquals(1, response.getImportedCount());
        assertEquals(1, response.getUpdatedCount());
        assertEquals(0, response.getFailedCount());
        assertEquals(0, response.getDuplicateCount());
        assertEquals(0, response.getMappingErrorCount());
        assertFalse(response.isErrorReportAvailable());

        verify(messageRepository, times(2)).save(any(CourseWhatsAppMessage.class));
        assertEquals("Hi {{studentName}}, explore {{courseName}} under {{programName}}.", existingMba.getMessageBody());
    }

    @Test
    void importExcel_ShouldReportUnknownCourseMismatchDuplicatesAndProvideErrorWorkbook() throws Exception {
        when(programRepository.findByIsDeletedFalseOrderByNameAsc()).thenReturn(List.of(ugProgram, pgProgram));
        when(courseRepository.findActiveCoursesWithProgramsAndType()).thenReturn(List.of(bbaCourse, mbaCourse));
        when(messageRepository.findByCourseIdAndMessageType(bbaCourse.getId(), WhatsAppMessageType.COURSE_INTRODUCTION))
                .thenReturn(Optional.empty());
        when(messageRepository.save(any(CourseWhatsAppMessage.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        byte[] workbookBytes = buildExcel(
                new String[]{"Programs", "Course Name", "Message", "Message Type"},
                new String[][]{
                        {"Undergraduate Program", "BBA", "Valid message for {{courseName}}", ""},
                        {"Undergraduate Program", "NonExistentCourse", "Should fail unknown course", "COURSE_INTRODUCTION"},
                        {"Undergraduate Program", "Master of Business Administration", "Wrong program link", "COURSE_INTRODUCTION"},
                        {"Undergraduate Program", "BBA", "Duplicate row in same Excel", "COURSE_INTRODUCTION"},
                        {"Undergraduate Program", "BBA", "Invalid {{unknownToken}} placeholder", "FOLLOWUP_1"}
                });

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "mixed_errors.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                workbookBytes);

        CourseWhatsAppBulkUploadResponse response = bulkImportService.importExcel(file);

        assertEquals(5, response.getTotalRows());
        assertEquals(1, response.getImportedCount());
        assertEquals(4, response.getFailedCount());
        assertEquals(1, response.getDuplicateCount());
        assertEquals(2, response.getMappingErrorCount());
        assertTrue(response.isErrorReportAvailable());
        assertEquals(4, response.getErrors().size());

        byte[] errorExcel = bulkImportService.getErrorFile(response.getImportId());
        assertNotNull(errorExcel);
        assertTrue(errorExcel.length > 0);
    }

    @Test
    void importExcel_ShouldRejectMissingRequiredHeadersAndBadFileFormats() throws Exception {
        MockMultipartFile badFormat = new MockMultipartFile(
                "file",
                "messages.txt",
                "text/plain",
                "hello".getBytes(StandardCharsets.UTF_8));
        assertThrows(BadRequestException.class, () -> bulkImportService.importExcel(badFormat));

        byte[] missingMsgHeader = buildExcel(
                new String[]{"Programs", "Course Name"},
                new String[][]{{"Undergraduate Program", "BBA"}});
        MockMultipartFile missingHeaderFile = new MockMultipartFile(
                "file",
                "bad_headers.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                missingMsgHeader);
        when(programRepository.findByIsDeletedFalseOrderByNameAsc()).thenReturn(List.of(ugProgram));
        when(courseRepository.findActiveCoursesWithProgramsAndType()).thenReturn(List.of(bbaCourse));

        BadRequestException ex = assertThrows(BadRequestException.class, () -> bulkImportService.importExcel(missingHeaderFile));
        assertTrue(ex.getMessage().contains("Message"));
    }

    private byte[] buildExcel(String[] headers, String[][] rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Messages");
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.length; c++) {
                headerRow.createCell(c).setCellValue(headers[c]);
            }
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) {
                    row.createCell(c).setCellValue(rows[r][c]);
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
