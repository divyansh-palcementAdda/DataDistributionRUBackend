package com.app.datadistribution.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.DataCenterUserPermission;

@Repository
public interface DataCenterUserPermissionRepository extends JpaRepository<DataCenterUserPermission, UUID> {

    List<DataCenterUserPermission> findByUserIdAndIsDeletedFalse(UUID userId);

    List<DataCenterUserPermission> findByIsDeletedFalse();

    Optional<DataCenterUserPermission> findByUserIdAndPermissionNameIgnoreCaseAndIsDeletedFalse(
            UUID userId, String permissionName);

    Optional<DataCenterUserPermission> findByUserIdAndPermissionNameIgnoreCase(
            UUID userId, String permissionName);
}
