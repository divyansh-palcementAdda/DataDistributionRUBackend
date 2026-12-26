-- ============================================================================
-- Migration: V14__multi_select_conditions_program_specialization_allocation_rules.sql
-- Description:
--   1. Support multi-select matching conditions on lead_allocation_rules for
--      Program, Course, Course Type, Specialization (Board), Stream, Grade, and Lead Source.
--   2. Backfill existing single-value rule conditions idempotently into join tables.
--   3. Record Program and Specialization attributes on lead_allocation_attempt_logs.
-- ============================================================================

CREATE TABLE IF NOT EXISTS lead_allocation_rule_programs (
    rule_id BINARY(16) NOT NULL,
    program_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, program_id),
    INDEX idx_larp_program_id (program_id),
    CONSTRAINT fk_larp_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larp_program FOREIGN KEY (program_id) REFERENCES programs (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_courses (
    rule_id BINARY(16) NOT NULL,
    course_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, course_id),
    INDEX idx_larc_course_id (course_id),
    CONSTRAINT fk_larc_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larc_course FOREIGN KEY (course_id) REFERENCES courses (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_course_types (
    rule_id BINARY(16) NOT NULL,
    course_type_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, course_type_id),
    INDEX idx_larct_course_type_id (course_type_id),
    CONSTRAINT fk_larct_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larct_course_type FOREIGN KEY (course_type_id) REFERENCES course_types (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_boards (
    rule_id BINARY(16) NOT NULL,
    board_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, board_id),
    INDEX idx_larb_board_id (board_id),
    CONSTRAINT fk_larb_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larb_board FOREIGN KEY (board_id) REFERENCES lead_boards (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_streams (
    rule_id BINARY(16) NOT NULL,
    stream_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, stream_id),
    INDEX idx_larst_stream_id (stream_id),
    CONSTRAINT fk_larst_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larst_stream FOREIGN KEY (stream_id) REFERENCES lead_streams (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_grades (
    rule_id BINARY(16) NOT NULL,
    grade_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, grade_id),
    INDEX idx_larg_grade_id (grade_id),
    CONSTRAINT fk_larg_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_larg_grade FOREIGN KEY (grade_id) REFERENCES lead_grades (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_sources (
    rule_id BINARY(16) NOT NULL,
    lead_source_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, lead_source_id),
    INDEX idx_lars_source_id (lead_source_id),
    CONSTRAINT fk_lars_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_lars_source FOREIGN KEY (lead_source_id) REFERENCES lead_sources (id)
);

INSERT IGNORE INTO lead_allocation_rule_courses (rule_id, course_id)
SELECT id, course_id FROM lead_allocation_rules WHERE course_id IS NOT NULL;

INSERT IGNORE INTO lead_allocation_rule_sources (rule_id, lead_source_id)
SELECT id, lead_source_id FROM lead_allocation_rules WHERE lead_source_id IS NOT NULL;

INSERT IGNORE INTO lead_allocation_rule_grades (rule_id, grade_id)
SELECT id, grade_id FROM lead_allocation_rules WHERE grade_id IS NOT NULL;

INSERT IGNORE INTO lead_allocation_rule_course_types (rule_id, course_type_id)
SELECT id, course_type_id FROM lead_allocation_rules WHERE course_type_id IS NOT NULL;

INSERT IGNORE INTO lead_allocation_rule_streams (rule_id, stream_id)
SELECT id, stream_id FROM lead_allocation_rules WHERE stream_id IS NOT NULL;

ALTER TABLE lead_allocation_attempt_logs
    ADD COLUMN IF NOT EXISTS program_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS program_name VARCHAR(200) NULL,
    ADD COLUMN IF NOT EXISTS board_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS board_name VARCHAR(150) NULL;
