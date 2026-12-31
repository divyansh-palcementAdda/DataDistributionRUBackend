package com.app.datadistribution.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterRecord;
import com.app.datadistribution.enums.DataCenterCommunityStatus;
import com.app.datadistribution.enums.DataCenterStage;
import com.app.datadistribution.enums.DataCenterValidationStatus;

import jakarta.persistence.LockModeType;

@Repository
public interface DataCenterRecordRepository
        extends JpaRepository<DataCenterRecord, UUID>, JpaSpecificationExecutor<DataCenterRecord> {

    @Override
    @EntityGraph(attributePaths = {
            "grade", "board", "stream", "courseType", "course", "program", "source",
            "collectedByUser", "validatedByUser", "communityOwnerUser",
            "currentAssignedUser", "importBatch"
    })
    Page<DataCenterRecord> findAll(@Nullable Specification<DataCenterRecord> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "grade", "board", "stream", "courseType", "course", "program", "source",
            "programs", "interestedCourses",
            "collectedByUser", "validatedByUser", "communityOwnerUser",
            "currentAssignedUser", "transferredByUser", "importBatch"
    })
    Optional<DataCenterRecord> findByIdAndIsDeletedFalse(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM DataCenterRecord r WHERE r.id = :id AND r.isDeleted = false")
    Optional<DataCenterRecord> findByIdForUpdate(@Param("id") UUID id);

    Optional<DataCenterRecord> findByNormalizedPhoneAndIsDeletedFalse(String normalizedPhone);

    Optional<DataCenterRecord> findByNormalizedPhone(String normalizedPhone);

    boolean existsByNormalizedPhone(String normalizedPhone);

    boolean existsByNormalizedPhoneAndIdNot(String normalizedPhone, UUID id);

    boolean existsByRecordCode(String recordCode);

    List<DataCenterRecord> findByNormalizedPhoneInAndIsDeletedFalse(Collection<String> normalizedPhones);

    long countByIsDeletedFalse();

    long countByCurrentStageAndIsDeletedFalse(DataCenterStage stage);

    long countByValidationStatusAndIsDeletedFalse(DataCenterValidationStatus status);

    long countByCommunityStatusAndIsDeletedFalse(DataCenterCommunityStatus status);

    long countByCurrentStageAndCommunityStatusAndTransferredToLeadFalseAndIsDeletedFalse(
            DataCenterStage stage, DataCenterCommunityStatus status);

    @Query("SELECT COUNT(r) FROM DataCenterRecord r "
            + "WHERE r.isDeleted = false AND r.currentAssignedUser.id = :userId "
            + "AND r.currentStage IN (com.app.datadistribution.enums.DataCenterStage.COLLECTED, com.app.datadistribution.enums.DataCenterStage.VALIDATION) "
            + "AND r.validationStatus = com.app.datadistribution.enums.DataCenterValidationStatus.PENDING")
    long countActiveValidationWorkloadByUserId(@Param("userId") UUID userId);

    @Query("SELECT COUNT(r) FROM DataCenterRecord r "
            + "WHERE r.isDeleted = false AND r.currentAssignedUser.id = :userId "
            + "AND r.currentStage = com.app.datadistribution.enums.DataCenterStage.COMMUNITY "
            + "AND r.validationStatus = com.app.datadistribution.enums.DataCenterValidationStatus.VALIDATED "
            + "AND r.transferredToLead = false "
            + "AND r.communityStatus IN (com.app.datadistribution.enums.DataCenterCommunityStatus.PENDING, com.app.datadistribution.enums.DataCenterCommunityStatus.IN_PROGRESS)")
    long countActiveCommunityWorkloadByUserId(@Param("userId") UUID userId);
}
