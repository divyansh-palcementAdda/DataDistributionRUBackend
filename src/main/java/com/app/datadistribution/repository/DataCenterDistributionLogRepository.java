package com.app.datadistribution.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterDistributionLog;
import com.app.datadistribution.enums.DataCenterStage;

@Repository
public interface DataCenterDistributionLogRepository extends JpaRepository<DataCenterDistributionLog, UUID> {

    @EntityGraph(attributePaths = {"record", "selectedUser"})
    Page<DataCenterDistributionLog> findByIsDeletedFalseOrderByAttemptTimestampDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"record", "selectedUser"})
    Page<DataCenterDistributionLog> findByStageAndIsDeletedFalseOrderByAttemptTimestampDesc(
            DataCenterStage stage, Pageable pageable);

    @EntityGraph(attributePaths = {"record", "selectedUser"})
    Page<DataCenterDistributionLog> findByRecordIdAndIsDeletedFalseOrderByAttemptTimestampDesc(
            UUID recordId, Pageable pageable);
}
