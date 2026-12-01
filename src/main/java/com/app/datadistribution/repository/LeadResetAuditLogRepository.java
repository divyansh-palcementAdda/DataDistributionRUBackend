package com.app.datadistribution.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.LeadResetAuditLog;

@Repository
public interface LeadResetAuditLogRepository extends JpaRepository<LeadResetAuditLog, UUID> {
    List<LeadResetAuditLog> findByLeadIdOrderByCreatedAtDesc(UUID leadId);
    List<LeadResetAuditLog> findByBatchIdOrderByCreatedAtAsc(UUID batchId);
}
