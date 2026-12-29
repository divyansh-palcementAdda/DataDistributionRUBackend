package com.app.datadistribution.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterAuditHistory;

@Repository
public interface DataCenterAuditHistoryRepository extends JpaRepository<DataCenterAuditHistory, UUID> {

    List<DataCenterAuditHistory> findByRecordIdAndIsDeletedFalseOrderByActionAtDesc(UUID recordId);

    Page<DataCenterAuditHistory> findByIsDeletedFalseOrderByActionAtDesc(Pageable pageable);
}
