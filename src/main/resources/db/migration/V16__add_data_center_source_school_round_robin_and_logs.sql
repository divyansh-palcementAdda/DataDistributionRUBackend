-- V16: Data Center Canonical Source, School Field, Configurable Round-Robin Distribution & Logs

ALTER TABLE data_center_records
    ADD COLUMN IF NOT EXISTS source_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS school VARCHAR(200) NULL;

SET @fk_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'data_center_records'
      AND CONSTRAINT_NAME = 'fk_dc_source'
);
SET @sql_fk := IF(@fk_exists = 0,
    'ALTER TABLE data_center_records ADD CONSTRAINT fk_dc_source FOREIGN KEY (source_id) REFERENCES lead_sources(id)',
    'SELECT 1');
PREPARE stmt_fk FROM @sql_fk;
EXECUTE stmt_fk;
DEALLOCATE PREPARE stmt_fk;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'data_center_records'
      AND INDEX_NAME = 'idx_dc_source'
);
SET @sql_idx := IF(@idx_exists = 0,
    'CREATE INDEX idx_dc_source ON data_center_records(source_id)',
    'SELECT 1');
PREPARE stmt_idx FROM @sql_idx;
EXECUTE stmt_idx;
DEALLOCATE PREPARE stmt_idx;

-- Backfill canonical source_id from legacy collection_source text where matching an active/existing LeadSource
UPDATE data_center_records r
JOIN lead_sources s
  ON s.is_deleted = b'0'
 AND (LOWER(TRIM(s.name)) = LOWER(TRIM(r.collection_source))
   OR LOWER(TRIM(s.code)) = LOWER(TRIM(r.collection_source)))
SET r.source_id = s.id
WHERE r.source_id IS NULL
  AND r.collection_source IS NOT NULL
  AND TRIM(r.collection_source) <> '';

-- Stage Round-Robin Distribution Config (one independent config per distributable stage)
CREATE TABLE IF NOT EXISTS data_center_stage_distribution_configs (
    id BINARY(16) NOT NULL PRIMARY KEY,
    stage VARCHAR(30) NOT NULL UNIQUE,
    enabled BIT(1) NOT NULL DEFAULT b'0',
    max_active_assignments INT NOT NULL DEFAULT 50,
    round_robin_cursor INT NOT NULL DEFAULT 0,
    last_assigned_user_id BINARY(16) NULL,
    last_assigned_at DATETIME(6) NULL,
    config_version BIGINT NOT NULL DEFAULT 1,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(100) NULL,
    updated_at DATETIME(6) NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    updated_by VARCHAR(100) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    CONSTRAINT fk_dc_dist_cfg_last_user FOREIGN KEY (last_assigned_user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Stage Participants (tracks Collection, Validation & Community assigned users + auto-applied stage permissions)
CREATE TABLE IF NOT EXISTS data_center_stage_participants (
    id BINARY(16) NOT NULL PRIMARY KEY,
    stage VARCHAR(30) NOT NULL,
    user_id BINARY(16) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    active BIT(1) NOT NULL DEFAULT b'1',
    auto_permissions_applied TEXT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(100) NULL,
    updated_at DATETIME(6) NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    updated_by VARCHAR(100) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    UNIQUE KEY uk_dc_stage_participant (stage, user_id),
    CONSTRAINT fk_dc_participant_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_dc_participant_stage_active ON data_center_stage_participants(stage, active, sort_order, is_deleted);

-- Round-Robin Distribution Attempt Audit Logs
CREATE TABLE IF NOT EXISTS data_center_distribution_logs (
    id BINARY(16) NOT NULL PRIMARY KEY,
    record_id BINARY(16) NOT NULL,
    record_code VARCHAR(60) NULL,
    stage VARCHAR(30) NOT NULL,
    config_id BINARY(16) NULL,
    config_version BIGINT NULL,
    trigger_event VARCHAR(60) NULL,
    attempt_timestamp DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    cursor_before INT NULL,
    cursor_after INT NULL,
    selected_user_id BINARY(16) NULL,
    selected_username VARCHAR(100) NULL,
    result VARCHAR(30) NOT NULL,
    user_workload_at_attempt INT NULL,
    max_configured_workload INT NULL,
    skipped_users_json TEXT NULL,
    failure_reason VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_by VARCHAR(100) NULL,
    updated_at DATETIME(6) NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    updated_by VARCHAR(100) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    CONSTRAINT fk_dc_dist_log_record FOREIGN KEY (record_id) REFERENCES data_center_records(id),
    CONSTRAINT fk_dc_dist_log_user FOREIGN KEY (selected_user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_dc_dist_log_stage_time ON data_center_distribution_logs(stage, attempt_timestamp DESC);
CREATE INDEX idx_dc_dist_log_record ON data_center_distribution_logs(record_id, attempt_timestamp DESC);
