-- ============================================================================
-- Migration: V12__add_poster_image_to_whatsapp_logs.sql
-- Description:
--   Record associated CourseImage poster ID on student_whatsapp_message_logs.
-- ============================================================================

ALTER TABLE student_whatsapp_message_logs
    ADD COLUMN IF NOT EXISTS poster_image_id BINARY(16) NULL,
    ADD INDEX idx_swml_poster_image (poster_image_id);
