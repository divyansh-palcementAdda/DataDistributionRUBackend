package com.app.datadistribution.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.LeadAllocationAttemptLog;

@Repository
public interface LeadAllocationAttemptLogRepository
        extends JpaRepository<LeadAllocationAttemptLog, UUID>, JpaSpecificationExecutor<LeadAllocationAttemptLog> {
}
