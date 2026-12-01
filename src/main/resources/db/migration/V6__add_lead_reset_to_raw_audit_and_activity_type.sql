-- ============================================================================
-- Migration: V6__add_lead_reset_to_raw_audit_and_activity_type.sql
-- Description:
--   1. Create dedicated independent audit table lead_reset_audit_logs to capture
--      every RESET_TO_RAW operation even when lead_status_histories are cleared.
--   2. Extend activity_logs.activity_type ENUM to include LEAD_RESET_TO_RAW.
-- ============================================================================

CREATE TABLE IF NOT EXISTS lead_reset_audit_logs (
    id BINARY(16) NOT NULL,
    lead_id BINARY(16) NOT NULL,
    lead_code VARCHAR(50) NULL,
    previous_status_id BINARY(16) NULL,
    previous_status_code VARCHAR(100) NULL,
    previous_status_name VARCHAR(150) NULL,
    new_status_id BINARY(16) NOT NULL,
    new_status_code VARCHAR(100) NOT NULL,
    new_status_name VARCHAR(150) NOT NULL,
    acting_admin_id BINARY(16) NOT NULL,
    acting_admin_username VARCHAR(150) NULL,
    operation_type VARCHAR(50) NOT NULL DEFAULT 'RESET_TO_RAW',
    history_handling VARCHAR(50) NOT NULL,
    cleared_history_count INT NOT NULL DEFAULT 0,
    reason VARCHAR(500) NULL,
    batch_id BINARY(16) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_lral_lead_id (lead_id),
    INDEX idx_lral_admin_id (acting_admin_id),
    INDEX idx_lral_batch_id (batch_id),
    INDEX idx_lral_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE activity_logs MODIFY COLUMN activity_type ENUM(
    'COURSE_CREATED',
    'COURSE_DELETED',
    'COURSE_PUBLISHED',
    'COURSE_UPDATED',
    'FOLLOWUP_REASSIGNED',
    'GLOBAL_LOGOUT',
    'LEAD_REASSIGNED',
    'LEAD_RESET_TO_RAW',
    'LOGIN',
    'LOGIN_FAILED',
    'LOGOUT',
    'PERMISSION_ASSIGNED',
    'PERMISSION_CREATED',
    'PERMISSION_DELETED',
    'PERMISSION_REMOVED',
    'PERMISSION_UPDATED',
    'REGISTER',
    'ROLE_ACTIVATED',
    'ROLE_CREATED',
    'ROLE_DEACTIVATED',
    'ROLE_DELETED',
    'ROLE_UPDATED',
    'TOKEN_REFRESH',
    'USER_CREATED',
    'USER_DELETED',
    'USER_REACTIVATED',
    'USER_ROLE_CHANGED',
    'USER_UPDATED'
) NOT NULL;
