package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterStageFieldConfig;
import com.app.datadistribution.enums.DataCenterStage;

@Repository
public interface DataCenterStageFieldConfigRepository extends JpaRepository<DataCenterStageFieldConfig, UUID> {

    List<DataCenterStageFieldConfig> findByIsDeletedFalseOrderByStageAscDisplayOrderAsc();

    List<DataCenterStageFieldConfig> findByStageAndIsDeletedFalseOrderByDisplayOrderAsc(DataCenterStage stage);

    Optional<DataCenterStageFieldConfig> findByStageAndFieldKeyAndIsDeletedFalse(DataCenterStage stage, String fieldKey);
}
