package com.app.datadistribution.enums;

public enum WhatsAppTemplateScope {
    GLOBAL("Global (All Courses)"),
    COURSE("Course Specific");

    private final String displayName;

    WhatsAppTemplateScope(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
