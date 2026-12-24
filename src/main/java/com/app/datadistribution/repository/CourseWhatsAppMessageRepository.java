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
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.CourseWhatsAppMessage;
import com.app.datadistribution.enums.WhatsAppMessageType;
import com.app.datadistribution.enums.WhatsAppTemplateScope;

@Repository
public interface CourseWhatsAppMessageRepository
        extends JpaRepository<CourseWhatsAppMessage, UUID>, JpaSpecificationExecutor<CourseWhatsAppMessage> {

    @Override
    @EntityGraph(attributePaths = {"course", "course.programs", "program"})
    Page<CourseWhatsAppMessage> findAll(@Nullable Specification<CourseWhatsAppMessage> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"course", "course.programs", "program"})
    Optional<CourseWhatsAppMessage> findByIdAndIsDeletedFalse(UUID id);

    // Fetches matching record regardless of soft-delete flag so upsert can reactivate without violating uk_cwm_scope_message_type.
    @EntityGraph(attributePaths = {"course", "program"})
    Optional<CourseWhatsAppMessage> findByCourseIdAndMessageType(UUID courseId, WhatsAppMessageType messageType);

    @EntityGraph(attributePaths = {"course", "course.programs", "program"})
    Optional<CourseWhatsAppMessage> findByCourseIdAndMessageTypeAndIsDeletedFalse(UUID courseId, WhatsAppMessageType messageType);

    Optional<CourseWhatsAppMessage> findByTemplateScopeAndMessageType(WhatsAppTemplateScope templateScope, WhatsAppMessageType messageType);

    Optional<CourseWhatsAppMessage> findByTemplateScopeAndMessageTypeAndIsDeletedFalse(WhatsAppTemplateScope templateScope, WhatsAppMessageType messageType);

    List<CourseWhatsAppMessage> findByTemplateScopeAndIsDeletedFalseOrderByMessageTypeAsc(WhatsAppTemplateScope templateScope);

    @EntityGraph(attributePaths = {"course", "course.programs", "program"})
    @Query("SELECT m FROM CourseWhatsAppMessage m WHERE m.course.id IN :courseIds AND m.messageType = :messageType AND m.isDeleted = false")
    List<CourseWhatsAppMessage> findByCourseIdsAndMessageTypeAndIsDeletedFalse(
            @Param("courseIds") Collection<UUID> courseIds,
            @Param("messageType") WhatsAppMessageType messageType);

    @EntityGraph(attributePaths = {"course", "course.programs", "program"})
    List<CourseWhatsAppMessage> findByCourseIdAndIsDeletedFalseOrderByMessageTypeAsc(UUID courseId);
}
