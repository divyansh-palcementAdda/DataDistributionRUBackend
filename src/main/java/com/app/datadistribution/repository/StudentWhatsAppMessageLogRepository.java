package com.app.datadistribution.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.StudentWhatsAppMessageLog;

@Repository
public interface StudentWhatsAppMessageLogRepository extends JpaRepository<StudentWhatsAppMessageLog, UUID> {

    @EntityGraph(attributePaths = {"lead", "course", "courseWhatsAppMessage"})
    Page<StudentWhatsAppMessageLog> findByLeadIdAndIsDeletedFalseOrderByCreatedAtDesc(UUID leadId, Pageable pageable);
}
