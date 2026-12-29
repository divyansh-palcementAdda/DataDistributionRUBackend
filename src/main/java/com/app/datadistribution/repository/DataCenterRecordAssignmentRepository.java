package com.app.datadistribution.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterRecordAssignment;

@Repository
public interface DataCenterRecordAssignmentRepository extends JpaRepository<DataCenterRecordAssignment, UUID> {

    List<DataCenterRecordAssignment> findByRecordIdAndIsDeletedFalseOrderByAssignedAtDesc(UUID recordId);
}
