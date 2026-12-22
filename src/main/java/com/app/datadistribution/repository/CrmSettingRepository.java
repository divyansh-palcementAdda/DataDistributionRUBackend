package com.app.datadistribution.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.app.datadistribution.entity.CrmSetting;

@Repository
public interface CrmSettingRepository extends JpaRepository<CrmSetting, UUID> {

    Optional<CrmSetting> findBySettingKeyAndIsDeletedFalse(String settingKey);
}
