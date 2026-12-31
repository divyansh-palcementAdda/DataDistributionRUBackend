package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterStageDistributionConfig;
import com.app.datadistribution.enums.DataCenterStage;

import jakarta.persistence.LockModeType;

@Repository
public interface DataCenterStageDistributionConfigRepository
        extends JpaRepository<DataCenterStageDistributionConfig, UUID> {

    Optional<DataCenterStageDistributionConfig> findByStageAndIsDeletedFalse(DataCenterStage stage);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM DataCenterStageDistributionConfig c WHERE c.stage = :stage AND c.isDeleted = false")
    Optional<DataCenterStageDistributionConfig> findByStageForUpdate(@Param("stage") DataCenterStage stage);

    List<DataCenterStageDistributionConfig> findByIsDeletedFalseOrderByStageAsc();
}
