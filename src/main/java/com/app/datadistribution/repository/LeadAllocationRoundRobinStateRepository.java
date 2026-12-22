package com.app.datadistribution.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.LeadAllocationRoundRobinState;

import jakarta.persistence.LockModeType;

@Repository
public interface LeadAllocationRoundRobinStateRepository extends JpaRepository<LeadAllocationRoundRobinState, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM LeadAllocationRoundRobinState s WHERE s.department.id = :departmentId AND s.isDeleted = false")
    Optional<LeadAllocationRoundRobinState> findByDepartmentIdForUpdate(@Param("departmentId") UUID departmentId);

    Optional<LeadAllocationRoundRobinState> findByDepartmentIdAndIsDeletedFalse(UUID departmentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM LeadAllocationRoundRobinState s WHERE s.ruleId = :ruleId AND s.isDeleted = false")
    Optional<LeadAllocationRoundRobinState> findByRuleIdForUpdate(@Param("ruleId") UUID ruleId);

    Optional<LeadAllocationRoundRobinState> findByRuleIdAndIsDeletedFalse(UUID ruleId);
}
