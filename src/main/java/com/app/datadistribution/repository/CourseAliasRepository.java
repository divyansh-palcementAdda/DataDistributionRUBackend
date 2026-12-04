package com.app.datadistribution.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.CourseAlias;

@Repository
public interface CourseAliasRepository extends JpaRepository<CourseAlias, UUID> {

    List<CourseAlias> findByCourseIdAndIsDeletedFalse(UUID courseId);

    List<CourseAlias> findByCourseIdAndActiveTrueAndIsDeletedFalse(UUID courseId);

    @EntityGraph(attributePaths = {"course"})
    @Query("SELECT a FROM CourseAlias a WHERE a.isDeleted = false AND a.active = true AND a.course.isDeleted = false AND a.course.status = com.app.datadistribution.enums.Status.ACTIVE")
    List<CourseAlias> findAllActiveAliases();

    @Query("SELECT a FROM CourseAlias a WHERE a.course.id IN :courseIds AND a.isDeleted = false AND a.active = true")
    List<CourseAlias> findActiveByCourseIds(@Param("courseIds") Collection<UUID> courseIds);

    boolean existsByNormalizedAliasAndIsDeletedFalseAndCourseIdNot(String normalizedAlias, UUID courseId);
}
