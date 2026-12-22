package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.LeadAllocationRule;

@Repository
public interface LeadAllocationRuleRepository
        extends JpaRepository<LeadAllocationRule, UUID>, JpaSpecificationExecutor<LeadAllocationRule> {

    @Override
    @EntityGraph(attributePaths = {"targetUser", "targetUsers", "targetDepartment", "targetDepartments", "course", "leadSource", "grade", "courseType", "stream"})
    Page<LeadAllocationRule> findAll(@Nullable Specification<LeadAllocationRule> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"targetUser", "targetUsers", "targetDepartment", "targetDepartments", "course", "leadSource", "grade", "courseType", "stream"})
    List<LeadAllocationRule> findByEnabledTrueAndIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc();

    @EntityGraph(attributePaths = {"targetUser", "targetUsers", "targetDepartment", "targetDepartments", "course", "leadSource", "grade", "courseType", "stream"})
    List<LeadAllocationRule> findByIsDeletedFalseOrderByPriorityAscCreatedAtAscIdAsc();

    @EntityGraph(attributePaths = {"targetUser", "targetUsers", "targetDepartment", "targetDepartments", "course", "leadSource", "grade", "courseType", "stream"})
    Optional<LeadAllocationRule> findByIdAndIsDeletedFalse(UUID id);
}
