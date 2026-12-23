package com.app.datadistribution.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.app.datadistribution.exception.BadRequestException;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() {
        fileStorageService = new FileStorageService();
        ReflectionTestUtils.setField(fileStorageService, "basePath", tempDir.toString());
        ReflectionTestUtils.setField(fileStorageService, "publicUrl", "/uploads");
    }

    @Test
    void storeLoadAndDeleteValidPng_ShouldSucceed() throws Exception {
        byte[] validPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        MockMultipartFile file = new MockMultipartFile("file", "poster.png", "image/png", validPng);

        String storedUrl = fileStorageService.storeFile(file, "courses/test/posters");
        assertTrue(storedUrl.startsWith("/uploads/courses/test/posters/"));
        assertTrue(fileStorageService.exists(storedUrl));
        assertEquals("image/png", fileStorageService.detectMediaType(storedUrl));
        assertArrayEquals(validPng, fileStorageService.loadFileBytes(storedUrl));

        assertTrue(fileStorageService.deleteFile(storedUrl));
        assertFalse(fileStorageService.exists(storedUrl));
    }

    @Test
    void storeSpoofedOrInvalidPosterFile_ShouldThrowBadRequest() {
        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file",
                "evil.png",
                "image/png",
                "not actually a png file at all!".getBytes());

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> fileStorageService.storeFile(spoofedPng, "courses/test/posters"));
        assertTrue(ex.getMessage().contains("Invalid image file content"));
    }
}
