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
    private UUID courseId;
    private String courseName;
    private String courseCode;
    private boolean hasPoster;
    private UUID posterImageId;
    private String displayName;
    private String fileName;
    private String contentType;
    private String posterFileEndpoint;
    private LocalDateTime updatedAt;
}
