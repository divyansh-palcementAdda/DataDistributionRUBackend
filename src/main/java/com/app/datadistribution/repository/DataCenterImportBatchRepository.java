package com.app.datadistribution.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterImportBatch;

@Repository
public interface DataCenterImportBatchRepository extends JpaRepository<DataCenterImportBatch, UUID> {

    Optional<DataCenterImportBatch> findByIdAndIsDeletedFalse(UUID id);

    Optional<DataCenterImportBatch> findByBatchCodeAndIsDeletedFalse(String batchCode);

    Page<DataCenterImportBatch> findByIsDeletedFalseOrderByCreatedAtDesc(Pageable pageable);

    Page<DataCenterImportBatch> findByUploadedByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(UUID userId, Pageable pageable);
}
