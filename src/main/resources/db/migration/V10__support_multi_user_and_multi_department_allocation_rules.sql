-- ============================================================================
-- Migration: V10__support_multi_user_and_multi_department_allocation_rules.sql
-- Description:
--   1. Support multiple target users across departments on lead_allocation_rules.
--   2. Support multiple target departments on lead_allocation_rules.
--   3. Support per-rule Round Robin state alongside per-department state.
--   4. Widen audit log target summary columns.
-- ============================================================================

CREATE TABLE IF NOT EXISTS lead_allocation_rule_target_users (
    rule_id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, user_id),
    INDEX idx_lartu_user_id (user_id),
    CONSTRAINT fk_lartu_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_lartu_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS lead_allocation_rule_target_departments (
    rule_id BINARY(16) NOT NULL,
    department_id BINARY(16) NOT NULL,
    PRIMARY KEY (rule_id, department_id),
    INDEX idx_lartd_dept_id (department_id),
    CONSTRAINT fk_lartd_rule FOREIGN KEY (rule_id) REFERENCES lead_allocation_rules (id),
    CONSTRAINT fk_lartd_dept FOREIGN KEY (department_id) REFERENCES departments (id)
);

INSERT IGNORE INTO lead_allocation_rule_target_users (rule_id, user_id)
SELECT id, target_user_id
FROM lead_allocation_rules
WHERE target_user_id IS NOT NULL;

INSERT IGNORE INTO lead_allocation_rule_target_departments (rule_id, department_id)
SELECT id, target_department_id
FROM lead_allocation_rules
WHERE target_department_id IS NOT NULL;

ALTER TABLE lead_allocation_round_robin_states
    MODIFY COLUMN department_id BINARY(16) NULL,
    ADD COLUMN IF NOT EXISTS rule_id BINARY(16) NULL,
    ADD UNIQUE KEY uk_lar_rr_rule (rule_id);

ALTER TABLE lead_allocation_attempt_logs
    MODIFY COLUMN target_user_name VARCHAR(500) NULL,
    MODIFY COLUMN target_department_name VARCHAR(500) NULL;
