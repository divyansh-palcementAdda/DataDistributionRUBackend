package com.app.datadistribution.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterTransferHistory;

@Repository
public interface DataCenterTransferHistoryRepository extends JpaRepository<DataCenterTransferHistory, UUID> {

    List<DataCenterTransferHistory> findByRecordIdAndIsDeletedFalseOrderByAttemptedAtDesc(UUID recordId);

    Page<DataCenterTransferHistory> findByIsDeletedFalseOrderByAttemptedAtDesc(Pageable pageable);
}
