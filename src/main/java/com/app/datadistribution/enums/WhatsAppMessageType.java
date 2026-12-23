package com.app.datadistribution.enums;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum WhatsAppMessageType {
    COURSE_INTRODUCTION("Course Introduction", "Course overview shared during initial student engagement", false),
    INITIAL_FOLLOWUP("Initial Follow-up", "First structured follow-up message for a prospective student", false),
    FOLLOWUP_1("Follow-up 1", "First follow-up milestone message", false),
    FOLLOWUP_2("Follow-up 2", "Second follow-up milestone message", false),
    FOLLOWUP_3("Follow-up 3", "Third follow-up milestone message", false),
    REGISTRATION_MESSAGE("Registration Message", "Admission registration guidance and fee details", false),
    REGISTRATION_FORM_MESSAGE("Registration Form Message", "Shares the registration form link with unregistered students", true),
    REGISTERED_MESSAGE("Registered Message", "Confirmation and onboarding message for registered students", false),
    OTHER("Other", "General course-specific WhatsApp communication", false);

    private final String displayName;
    private final String description;
    private final boolean registrationFormLinkPreferred;

    public static Optional<WhatsAppMessageType> fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("[\\s-]+", "_");
        return Arrays.stream(values())
                .filter(type -> type.name().equals(normalized)
                        || type.displayName.toUpperCase(Locale.ROOT).replaceAll("[\\s-]+", "_").equals(normalized))
                .findFirst();
    }
}
