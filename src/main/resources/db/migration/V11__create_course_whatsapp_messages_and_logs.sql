-- ============================================================================
-- Migration: V11__create_course_whatsapp_messages_and_logs.sql
-- Description:
--   1. Create course_whatsapp_messages table for dynamic per-course WhatsApp templates.
--   2. Create student_whatsapp_message_logs table for WhatsApp prepare/open/alternate-number auditing.
--   3. Ensure WHATSAPP_REGISTRATION_FORM_URL setting exists in crm_settings (empty by default).
-- ============================================================================

CREATE TABLE IF NOT EXISTS course_whatsapp_messages (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    course_id BINARY(16) NOT NULL,
    program_id BINARY(16) NULL,
    message_type VARCHAR(60) NOT NULL,
    title VARCHAR(200) NULL,
    message_body TEXT NOT NULL,
    enabled BIT(1) NOT NULL DEFAULT b'1',
    notes VARCHAR(500) NULL,
    UNIQUE KEY uk_cwm_course_message_type (course_id, message_type),
    INDEX idx_cwm_course (course_id),
    INDEX idx_cwm_program (program_id),
    INDEX idx_cwm_type_enabled (message_type, enabled, is_deleted),
    CONSTRAINT fk_cwm_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_cwm_program FOREIGN KEY (program_id) REFERENCES programs (id)
);

CREATE TABLE IF NOT EXISTS student_whatsapp_message_logs (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    lead_id BINARY(16) NOT NULL,
    course_id BINARY(16) NULL,
    course_whatsapp_message_id BINARY(16) NULL,
    message_type VARCHAR(60) NOT NULL,
    initiating_user_id BINARY(16) NULL,
    initiating_user_name VARCHAR(150) NULL,
    assigned_counselor_id BINARY(16) NULL,
    assigned_counselor_name VARCHAR(150) NULL,
    recipient_phone_masked VARCHAR(40) NULL,
    alternate_number_used BIT(1) NOT NULL DEFAULT b'0',
    result_status VARCHAR(50) NOT NULL,
    whats_app_opened BIT(1) NOT NULL DEFAULT b'0',
    opened_at DATETIME(6) NULL,
    details VARCHAR(1000) NULL,
    INDEX idx_swml_lead_created (lead_id, created_at),
    INDEX idx_swml_course (course_id),
    INDEX idx_swml_initiator (initiating_user_id),
    INDEX idx_swml_status (result_status),
    CONSTRAINT fk_swml_lead FOREIGN KEY (lead_id) REFERENCES leads (id),
    CONSTRAINT fk_swml_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_swml_template FOREIGN KEY (course_whatsapp_message_id) REFERENCES course_whatsapp_messages (id),
    CONSTRAINT fk_swml_initiator FOREIGN KEY (initiating_user_id) REFERENCES users (id),
    CONSTRAINT fk_swml_counselor FOREIGN KEY (assigned_counselor_id) REFERENCES users (id)
);

INSERT IGNORE INTO crm_settings (id, created_at, created_by, is_deleted, setting_key, setting_value, description)
VALUES (
    UNHEX(REPLACE(UUID(), '-', '')),
    UTC_TIMESTAMP(6),
    'SYSTEM_MIGRATION',
    b'0',
    'WHATSAPP_REGISTRATION_FORM_URL',
    '',
    'Dynamic student registration form URL injected into {{registrationFormLink}} for WhatsApp messaging.'
);
