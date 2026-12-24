-- ============================================================================
-- Migration: V13__decouple_course_whatsapp_templates_and_multi_posters.sql
-- Description:
--   1. Support GLOBAL and COURSE-specific templates on course_whatsapp_messages
--      by making course_id nullable and keying uniqueness by (scope_key, message_type).
--   2. Preserve all existing course-specific templates and populate scope_key cleanly.
--   3. Extend course_images metadata to support multiple rich posters per course.
-- ============================================================================

ALTER TABLE course_whatsapp_messages
    MODIFY COLUMN course_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS template_scope VARCHAR(20) NOT NULL DEFAULT 'COURSE',
    ADD COLUMN IF NOT EXISTS scope_key VARCHAR(64) NOT NULL DEFAULT '';

UPDATE course_whatsapp_messages
SET template_scope = 'COURSE',
    scope_key = LOWER(INSERT(INSERT(INSERT(INSERT(HEX(course_id), 9, 0, '-'), 14, 0, '-'), 19, 0, '-'), 24, 0, '-'))
WHERE course_id IS NOT NULL
  AND (scope_key IS NULL OR scope_key = '');

UPDATE course_whatsapp_messages
SET template_scope = 'GLOBAL',
    scope_key = 'GLOBAL'
WHERE course_id IS NULL
  AND (scope_key IS NULL OR scope_key = '');

ALTER TABLE course_whatsapp_messages
    ADD INDEX idx_cwm_course_id (course_id);

ALTER TABLE course_whatsapp_messages
    DROP INDEX uk_cwm_course_message_type,
    ADD UNIQUE KEY uk_cwm_scope_message_type (scope_key, message_type),
    ADD INDEX idx_cwm_scope_type_enabled (template_scope, message_type, enabled, is_deleted);

ALTER TABLE course_images
    ADD COLUMN IF NOT EXISTS description VARCHAR(500) NULL,
    ADD COLUMN IF NOT EXISTS category VARCHAR(100) NULL,
    ADD COLUMN IF NOT EXISTS mime_type VARCHAR(100) NULL,
    ADD COLUMN IF NOT EXISTS file_size BIGINT NULL,
    ADD INDEX idx_course_images_course_active (course_id, is_active, is_deleted, display_order);
