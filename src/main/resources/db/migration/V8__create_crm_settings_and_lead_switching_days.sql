-- ============================================================================
-- Migration: V8__create_crm_settings_and_lead_switching_days.sql
-- Description:
--   1. Create crm_settings key-value configuration table for dynamic CRM settings.
--   2. Seed default LEAD_AUTO_SWITCHING_DAYS = 15 idempotently.
-- ============================================================================

CREATE TABLE IF NOT EXISTS crm_settings (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    setting_key VARCHAR(100) NOT NULL,
    setting_value VARCHAR(500) NOT NULL,
    description VARCHAR(500) NULL,
    UNIQUE KEY uk_crm_setting_key (setting_key)
);

INSERT IGNORE INTO crm_settings (
    id,
    created_at,
    created_by,
    is_deleted,
    setting_key,
    setting_value,
    description
) VALUES (
    UNHEX(REPLACE(UUID(), '-', '')),
    NOW(6),
    'SYSTEM',
    b'0',
    'LEAD_AUTO_SWITCHING_DAYS',
    '15',
    'Number of days after which a duplicate lead in follow-up status becomes eligible for automatic switching.'
);
