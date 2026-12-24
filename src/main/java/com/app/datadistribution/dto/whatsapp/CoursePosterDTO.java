package com.app.datadistribution.dto.whatsapp;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CoursePosterDTO {
    private UUID id;
    private UUID courseId;
    private String courseName;
    private String courseCode;
    private boolean hasPoster;
    private UUID posterImageId;
    private String displayName;
    private String description;
    private String category;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private Integer displayOrder;
    private boolean active;
    private boolean isDefault;
    private String imageUrl;
    private String posterFileEndpoint;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
