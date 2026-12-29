package com.app.datadistribution.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterStageHistory;

@Repository
public interface DataCenterStageHistoryRepository extends JpaRepository<DataCenterStageHistory, UUID> {

    List<DataCenterStageHistory> findByRecordIdAndIsDeletedFalseOrderByChangedAtDesc(UUID recordId);
}
