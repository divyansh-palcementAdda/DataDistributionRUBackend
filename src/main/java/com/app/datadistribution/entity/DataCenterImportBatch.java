package com.app.datadistribution.entity;

import com.app.datadistribution.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
    name = "data_center_import_batches",
    indexes = {
        @Index(name = "idx_dc_batch_uploader", columnList = "uploaded_by_user_id"),
        @Index(name = "idx_dc_batch_created_at", columnList = "created_at")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DataCenterImportBatch extends BaseEntity {

    @Column(name = "batch_code", nullable = false, unique = true, length = 80)
    private String batchCode;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "collection_source", length = 150)
    private String collectionSource;

    @Column(name = "collection_campaign", length = 150)
    private String collectionCampaign;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_user_id")
    private User uploadedByUser;

    @Column(name = "uploaded_by_username", length = 120)
    private String uploadedByUsername;

    @Column(name = "total_rows", nullable = false)
    @Builder.Default
    private int totalRows = 0;

    @Column(name = "accepted_rows", nullable = false)
    @Builder.Default
    private int acceptedRows = 0;

    @Column(name = "duplicate_rows", nullable = false)
    @Builder.Default
    private int duplicateRows = 0;

    @Column(name = "failed_rows", nullable = false)
    @Builder.Default
    private int failedRows = 0;

    @Column(name = "updated_rows", nullable = false)
    @Builder.Default
    private int updatedRows = 0;

    @Column(name = "status", nullable = false, length = 40)
    @Builder.Default
    private String status = "COMPLETED";

    @Column(name = "mapping_json", columnDefinition = "TEXT")
    private String mappingJson;

    @Column(name = "errors_json", columnDefinition = "LONGTEXT")
    private String errorsJson;
}
