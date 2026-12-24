package com.app.datadistribution.dto.whatsapp;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CoursePosterMetadataRequest {
    @Size(max = 150, message = "Poster name must not exceed 150 characters")
    private String displayName;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @Size(max = 100, message = "Category must not exceed 100 characters")
    private String category;

    private Integer displayOrder;

    private Boolean active;

    private Boolean isDefault;
}
