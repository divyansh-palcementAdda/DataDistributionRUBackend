package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.User;

import jakarta.persistence.LockModeType;

@Repository
public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    Optional<User> findByEmailIgnoreCaseOrUsernameIgnoreCase(String email, String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id AND u.isDeleted = false")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Query("SELECT DISTINCT u FROM User u JOIN u.departments d LEFT JOIN FETCH u.roles LEFT JOIN FETCH u.departments "
         + "WHERE d.id = :departmentId AND u.isDeleted = false AND u.active = true AND u.locked = false "
         + "ORDER BY u.createdAt ASC, u.id ASC")
    List<User> findActiveUsersByDepartmentId(@Param("departmentId") UUID departmentId);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles WHERE u.isDeleted = false ORDER BY u.firstName ASC, u.lastName ASC")
    List<User> findAllNonDeletedWithRoles();
}
