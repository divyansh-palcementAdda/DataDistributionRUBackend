-- ============================================================================
-- Migration: V15__create_data_center_module_tables.sql
-- Description:
--   1. Create independent Data Center tables (separate from leads):
--      - data_center_import_batches
--      - data_center_records (unique normalized_phone)
--      - data_center_record_interested_courses
--      - data_center_record_programs
--      - data_center_stage_history
--      - data_center_audit_history
--      - data_center_record_assignments
--      - data_center_transfer_history
--      - data_center_stage_field_configs
--      - data_center_user_permissions
-- ============================================================================

CREATE TABLE IF NOT EXISTS data_center_import_batches (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    batch_code VARCHAR(80) NOT NULL,
    file_name VARCHAR(255) NULL,
    collection_source VARCHAR(150) NULL,
    collection_campaign VARCHAR(150) NULL,
    uploaded_by_user_id BINARY(16) NULL,
    uploaded_by_username VARCHAR(120) NULL,
    total_rows INT NOT NULL DEFAULT 0,
    accepted_rows INT NOT NULL DEFAULT 0,
    duplicate_rows INT NOT NULL DEFAULT 0,
    failed_rows INT NOT NULL DEFAULT 0,
    updated_rows INT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL,
    mapping_json TEXT NULL,
    errors_json LONGTEXT NULL,
    UNIQUE KEY uk_dc_batch_code (batch_code),
    INDEX idx_dc_batch_uploader (uploaded_by_user_id),
    INDEX idx_dc_batch_created_at (created_at),
    CONSTRAINT fk_dc_batch_uploader FOREIGN KEY (uploaded_by_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_records (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    record_code VARCHAR(60) NOT NULL,

    -- Student Basic Information
    full_name VARCHAR(150) NULL,
    student_phone VARCHAR(20) NOT NULL,
    normalized_phone VARCHAR(20) NOT NULL,
    original_collected_phone VARCHAR(20) NULL,
    phone_ownership_type VARCHAR(30) NOT NULL DEFAULT 'UNKNOWN',
    parent_guardian_phone VARCHAR(20) NULL,
    alternate_phone_number VARCHAR(20) NULL,
    email VARCHAR(120) NULL,
    city VARCHAR(100) NULL,
    state VARCHAR(100) NULL,
    country VARCHAR(100) NULL,
    address VARCHAR(500) NULL,
    date_of_birth DATE NULL,
    gender VARCHAR(30) NULL,
    preferred_study_state VARCHAR(100) NULL,
    preferred_study_city VARCHAR(100) NULL,

    -- Academic Information
    grade_id BINARY(16) NULL,
    board_id BINARY(16) NULL,
    stream_id BINARY(16) NULL,
    course_type_id BINARY(16) NULL,
    course_id BINARY(16) NULL,
    program_id BINARY(16) NULL,
    specialization VARCHAR(150) NULL,
    student_category VARCHAR(100) NULL,
    academic_session VARCHAR(50) NULL,
    academic_year VARCHAR(50) NULL,
    passing_year INT NULL,
    current_academic_status VARCHAR(100) NULL,

    -- Source & Ownership Metadata
    collection_source VARCHAR(150) NULL,
    original_import_source VARCHAR(150) NULL,
    collection_campaign VARCHAR(150) NULL,
    source_remarks TEXT NULL,
    import_batch_id BINARY(16) NULL,
    collected_by_user_id BINARY(16) NULL,
    collected_at DATETIME(6) NULL,
    validated_by_user_id BINARY(16) NULL,
    validated_at DATETIME(6) NULL,
    community_owner_user_id BINARY(16) NULL,
    community_updated_at DATETIME(6) NULL,
    current_assigned_user_id BINARY(16) NULL,

    -- Workflow State
    current_stage VARCHAR(30) NOT NULL DEFAULT 'COLLECTED',
    validation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    community_status VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED',
    rejection_reason VARCHAR(255) NULL,
    validation_remarks TEXT NULL,
    community_remarks TEXT NULL,
    last_contacted_at DATETIME(6) NULL,
    next_follow_up_date DATETIME(6) NULL,

    -- Lead Transfer Tracking
    transferred_to_lead BIT(1) NOT NULL DEFAULT b'0',
    transferred_lead_id BINARY(16) NULL,
    transferred_lead_code VARCHAR(60) NULL,
    transferred_at DATETIME(6) NULL,
    transferred_by_user_id BINARY(16) NULL,

    UNIQUE KEY uk_dc_record_code (record_code),
    UNIQUE KEY uk_dc_normalized_phone (normalized_phone),
    INDEX idx_dc_stage (current_stage, is_deleted),
    INDEX idx_dc_validation_status (validation_status, is_deleted),
    INDEX idx_dc_community_status (community_status, is_deleted),
    INDEX idx_dc_batch (import_batch_id),
    INDEX idx_dc_collected_by (collected_by_user_id),
    INDEX idx_dc_assigned_user (current_assigned_user_id),
    INDEX idx_dc_created_at (created_at),
    INDEX idx_dc_transferred (transferred_to_lead, is_deleted),
    CONSTRAINT fk_dc_grade FOREIGN KEY (grade_id) REFERENCES lead_grades (id),
    CONSTRAINT fk_dc_board FOREIGN KEY (board_id) REFERENCES lead_boards (id),
    CONSTRAINT fk_dc_stream FOREIGN KEY (stream_id) REFERENCES lead_streams (id),
    CONSTRAINT fk_dc_course_type FOREIGN KEY (course_type_id) REFERENCES course_types (id),
    CONSTRAINT fk_dc_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_dc_program FOREIGN KEY (program_id) REFERENCES programs (id),
    CONSTRAINT fk_dc_batch FOREIGN KEY (import_batch_id) REFERENCES data_center_import_batches (id),
    CONSTRAINT fk_dc_collected_by FOREIGN KEY (collected_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_dc_validated_by FOREIGN KEY (validated_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_dc_community_owner FOREIGN KEY (community_owner_user_id) REFERENCES users (id),
    CONSTRAINT fk_dc_assigned_user FOREIGN KEY (current_assigned_user_id) REFERENCES users (id),
    CONSTRAINT fk_dc_transferred_by FOREIGN KEY (transferred_by_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_record_interested_courses (
    record_id BINARY(16) NOT NULL,
    course_id BINARY(16) NOT NULL,
    PRIMARY KEY (record_id, course_id),
    CONSTRAINT fk_dcic_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcic_course FOREIGN KEY (course_id) REFERENCES courses (id)
);

CREATE TABLE IF NOT EXISTS data_center_record_programs (
    record_id BINARY(16) NOT NULL,
    program_id BINARY(16) NOT NULL,
    PRIMARY KEY (record_id, program_id),
    CONSTRAINT fk_dcp_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcp_program FOREIGN KEY (program_id) REFERENCES programs (id)
);

CREATE TABLE IF NOT EXISTS data_center_stage_history (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    record_id BINARY(16) NOT NULL,
    from_stage VARCHAR(30) NULL,
    to_stage VARCHAR(30) NOT NULL,
    from_validation_status VARCHAR(30) NULL,
    to_validation_status VARCHAR(30) NULL,
    from_community_status VARCHAR(30) NULL,
    to_community_status VARCHAR(30) NULL,
    reason VARCHAR(255) NULL,
    remarks TEXT NULL,
    changed_by_user_id BINARY(16) NULL,
    changed_by_username VARCHAR(120) NULL,
    changed_at DATETIME(6) NOT NULL,
    INDEX idx_dcsh_record_id (record_id),
    INDEX idx_dcsh_changed_at (changed_at),
    CONSTRAINT fk_dcsh_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcsh_user FOREIGN KEY (changed_by_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_audit_history (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    record_id BINARY(16) NOT NULL,
    action_type VARCHAR(60) NOT NULL,
    actor_user_id BINARY(16) NULL,
    actor_username VARCHAR(120) NULL,
    field_changes_json TEXT NULL,
    details TEXT NULL,
    action_at DATETIME(6) NOT NULL,
    INDEX idx_dcah_record_id (record_id),
    INDEX idx_dcah_action_type (action_type),
    INDEX idx_dcah_action_at (action_at),
    CONSTRAINT fk_dcah_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcah_actor FOREIGN KEY (actor_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_record_assignments (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    record_id BINARY(16) NOT NULL,
    stage VARCHAR(30) NOT NULL,
    previous_owner_user_id BINARY(16) NULL,
    new_owner_user_id BINARY(16) NULL,
    assigned_by_user_id BINARY(16) NULL,
    remarks VARCHAR(500) NULL,
    assigned_at DATETIME(6) NOT NULL,
    INDEX idx_dcra_record_id (record_id),
    INDEX idx_dcra_new_owner (new_owner_user_id),
    CONSTRAINT fk_dcra_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcra_prev_owner FOREIGN KEY (previous_owner_user_id) REFERENCES users (id),
    CONSTRAINT fk_dcra_new_owner FOREIGN KEY (new_owner_user_id) REFERENCES users (id),
    CONSTRAINT fk_dcra_assigned_by FOREIGN KEY (assigned_by_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_transfer_history (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    record_id BINARY(16) NOT NULL,
    lead_source_id BINARY(16) NULL,
    lead_source_name VARCHAR(150) NULL,
    transfer_status VARCHAR(40) NOT NULL,
    target_lead_id BINARY(16) NULL,
    target_lead_code VARCHAR(60) NULL,
    outcome_details TEXT NULL,
    error_message TEXT NULL,
    initiated_by_user_id BINARY(16) NULL,
    initiated_by_username VARCHAR(120) NULL,
    attempted_at DATETIME(6) NOT NULL,
    INDEX idx_dcth_record_id (record_id),
    INDEX idx_dcth_status (transfer_status),
    INDEX idx_dcth_attempted_at (attempted_at),
    CONSTRAINT fk_dcth_record FOREIGN KEY (record_id) REFERENCES data_center_records (id),
    CONSTRAINT fk_dcth_lead_source FOREIGN KEY (lead_source_id) REFERENCES lead_sources (id),
    CONSTRAINT fk_dcth_initiator FOREIGN KEY (initiated_by_user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS data_center_stage_field_configs (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    stage VARCHAR(30) NOT NULL,
    field_key VARCHAR(80) NOT NULL,
    field_label VARCHAR(120) NOT NULL,
    field_group VARCHAR(100) NULL,
    mandatory_for_completion BIT(1) NOT NULL DEFAULT b'0',
    visible_by_default BIT(1) NOT NULL DEFAULT b'1',
    editable_by_default BIT(1) NOT NULL DEFAULT b'1',
    display_order INT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_dcsfc_stage_field (stage, field_key),
    INDEX idx_dcsfc_stage (stage)
);

CREATE TABLE IF NOT EXISTS data_center_user_permissions (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    user_id BINARY(16) NOT NULL,
    permission_name VARCHAR(120) NOT NULL,
    grant_type VARCHAR(20) NOT NULL,
    UNIQUE KEY uk_dcup_user_perm (user_id, permission_name),
    INDEX idx_dcup_user (user_id),
    CONSTRAINT fk_dcup_user FOREIGN KEY (user_id) REFERENCES users (id)
);
