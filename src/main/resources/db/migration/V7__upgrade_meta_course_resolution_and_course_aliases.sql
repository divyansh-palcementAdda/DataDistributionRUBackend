-- ============================================================================
-- Migration: V7__upgrade_meta_course_resolution_and_course_aliases.sql
-- Description:
--   1. Create normalized DB-backed course_aliases table for Course Master.
--   2. Add form_name, resolution_confidence, metadata_error columns and widen
--      mapping_reason on meta_webhook_events for full Meta resolution traceability.
-- ============================================================================

CREATE TABLE IF NOT EXISTS course_aliases (
    id BINARY(16) NOT NULL PRIMARY KEY,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(255) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    updated_at DATETIME(6) NULL,
    updated_by VARCHAR(255) NULL,
    course_id BINARY(16) NOT NULL,
    alias_name VARCHAR(150) NOT NULL,
    normalized_alias VARCHAR(150) NOT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    INDEX idx_course_alias_norm (normalized_alias),
    INDEX idx_course_alias_course_id (course_id),
    CONSTRAINT fk_course_alias_course FOREIGN KEY (course_id) REFERENCES courses (id)
);

ALTER TABLE meta_webhook_events
    ADD COLUMN IF NOT EXISTS form_name VARCHAR(255) NULL,
    ADD COLUMN IF NOT EXISTS resolution_confidence VARCHAR(32) NULL,
    ADD COLUMN IF NOT EXISTS metadata_error TEXT NULL,
    MODIFY COLUMN mapping_reason VARCHAR(500) NULL;
