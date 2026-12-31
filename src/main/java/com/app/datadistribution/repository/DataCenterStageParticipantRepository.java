package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterStageParticipant;
import com.app.datadistribution.enums.DataCenterStage;

@Repository
public interface DataCenterStageParticipantRepository extends JpaRepository<DataCenterStageParticipant, UUID> {

    @EntityGraph(attributePaths = {"user"})
    List<DataCenterStageParticipant> findByStageAndIsDeletedFalseOrderBySortOrderAscCreatedAtAsc(DataCenterStage stage);

    @EntityGraph(attributePaths = {"user"})
    List<DataCenterStageParticipant> findByUserIdAndIsDeletedFalse(UUID userId);

    Optional<DataCenterStageParticipant> findByStageAndUserId(DataCenterStage stage, UUID userId);

    Optional<DataCenterStageParticipant> findByStageAndUserIdAndIsDeletedFalse(DataCenterStage stage, UUID userId);
}
