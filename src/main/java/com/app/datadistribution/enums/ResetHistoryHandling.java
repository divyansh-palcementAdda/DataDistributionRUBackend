package com.app.datadistribution.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum ResetHistoryHandling {
    PRESERVE,
    CLEAR;

    public String toAuditLabel() {
        return this == CLEAR ? "CLEAR_HISTORY" : "PRESERVE_HISTORY";
    }

    @JsonCreator
    public static ResetHistoryHandling fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        if ("PRESERVE".equals(normalized) || "PRESERVE_HISTORY".equals(normalized)) {
            return PRESERVE;
        }
        if ("CLEAR".equals(normalized) || "CLEAR_HISTORY".equals(normalized)) {
            return CLEAR;
        }
        throw new IllegalArgumentException("Invalid history handling option: " + value + ". Allowed values: PRESERVE, CLEAR");
    }
}
