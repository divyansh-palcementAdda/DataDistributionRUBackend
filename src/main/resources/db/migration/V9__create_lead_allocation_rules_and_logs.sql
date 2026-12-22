-- ============================================================================
-- Migration: V9__create_lead_allocation_rules_and_logs.sql
-- Description:
--   1. Create lead_allocation_rules table for dynamic rule-based auto-allocation.
--   2. Create lead_allocation_round_robin_states table for persistent department RR state.
--   3. Create lead_allocation_attempt_logs table for allocation/skip/failure auditing.
--   4. Seed default allocation rules engine setting in crm_settings idempotently.
-- ============================================================================

CREATE TABLE IF NOT EXISTS lead_allocation_rules (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    rule_name VARCHAR(150) NOT NULL,
    description VARCHAR(500) NULL,
    enabled BIT(1) NOT NULL DEFAULT b'1',
    priority INT NOT NULL,
    target_type VARCHAR(30) NOT NULL,
    target_user_id BINARY(16) NULL,
    target_department_id BINARY(16) NULL,
    course_id BINARY(16) NULL,
    lead_source_id BINARY(16) NULL,
    grade_id BINARY(16) NULL,
    course_type_id BINARY(16) NULL,
    stream_id BINARY(16) NULL,
    INDEX idx_lar_enabled_priority (enabled, priority, is_deleted),
    INDEX idx_lar_course (course_id),
    INDEX idx_lar_source (lead_source_id),
    INDEX idx_lar_grade (grade_id),
    INDEX idx_lar_course_type (course_type_id),
    INDEX idx_lar_stream (stream_id),
    CONSTRAINT fk_lar_target_user FOREIGN KEY (target_user_id) REFERENCES users (id),
    CONSTRAINT fk_lar_target_dept FOREIGN KEY (target_department_id) REFERENCES departments (id),
    CONSTRAINT fk_lar_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_lar_lead_source FOREIGN KEY (lead_source_id) REFERENCES lead_sources (id),
    CONSTRAINT fk_lar_grade FOREIGN KEY (grade_id) REFERENCES grades (id),
    CONSTRAINT fk_lar_course_type FOREIGN KEY (course_type_id) REFERENCES course_types (id),
    CONSTRAINT fk_lar_stream FOREIGN KEY (stream_id) REFERENCES streams (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_round_robin_states (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    department_id BINARY(16) NOT NULL,
    last_assigned_user_id BINARY(16) NULL,
    last_assigned_at DATETIME(6) NULL,
    UNIQUE KEY uk_lar_rr_department (department_id),
    CONSTRAINT fk_lar_rr_dept FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT fk_lar_rr_last_user FOREIGN KEY (last_assigned_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_attempt_logs (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    lead_id BINARY(16) NULL,
    lead_code VARCHAR(60) NULL,
    lead_source_id BINARY(16) NULL,
    lead_source_name VARCHAR(150) NULL,
    course_id BINARY(16) NULL,
    course_name VARCHAR(200) NULL,
    grade_id BINARY(16) NULL,
    grade_name VARCHAR(100) NULL,
    course_type_id BINARY(16) NULL,
    course_type_name VARCHAR(100) NULL,
    stream_id BINARY(16) NULL,
    stream_name VARCHAR(100) NULL,
    matching_rule_id BINARY(16) NULL,
    matching_rule_name VARCHAR(150) NULL,
    matching_rule_priority INT NULL,
    target_type VARCHAR(30) NULL,
    target_user_id BINARY(16) NULL,
    target_user_name VARCHAR(150) NULL,
    target_department_id BINARY(16) NULL,
    target_department_name VARCHAR(150) NULL,
    attempt_time DATETIME(6) NOT NULL,
    result_status VARCHAR(40) NOT NULL,
    assigned_user_id BINARY(16) NULL,
    assigned_user_name VARCHAR(150) NULL,
    failure_reason VARCHAR(100) NULL,
    failure_details TEXT NULL,
    considered_users_json TEXT NULL,
    skipped_users_count INT NULL,
    initiating_source VARCHAR(60) NULL,
    initiating_actor VARCHAR(150) NULL,
    INDEX idx_laal_lead_id (lead_id),
    INDEX idx_laal_attempt_time (attempt_time),
    INDEX idx_laal_result_status (result_status),
    INDEX idx_laal_failure_reason (failure_reason),
    INDEX idx_laal_matching_rule (matching_rule_id),
    INDEX idx_laal_target_dept (target_department_id),
    INDEX idx_laal_assigned_user (assigned_user_id)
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
    'LEAD_ALLOCATION_RULES_ENGINE_ENABLED',
    'true',
    'Controls whether the dynamic CRM lead auto-allocation rules engine evaluates incoming unallocated leads.'
);
