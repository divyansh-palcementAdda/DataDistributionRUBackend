package com.app.datadistribution.service.interfaces;

import java.util.UUID;

import org.springframework.web.multipart.MultipartFile;

import com.app.datadistribution.dto.whatsapp.CourseWhatsAppBulkUploadResponse;
import com.app.datadistribution.exception.BadRequestException;

public interface ICourseWhatsAppBulkImportService {

    CourseWhatsAppBulkUploadResponse importExcel(MultipartFile file) throws BadRequestException;

    byte[] generateTemplate();

    byte[] getErrorFile(UUID importId);
}
