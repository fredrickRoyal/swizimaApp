package com.swizima.stafftrackapi.entity.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

public enum EngagementType {
    TRAVEL,
    MEETING,
    WORKSHOP,
    FIELD_ASSIGNMENT,
    OFFICIAL_ENGAGEMENT;

    @JsonCreator
    public static EngagementType fromJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[\\s\\-]+", "_");
        if ("ENGAGEMENT".equals(norm)) {
            return OFFICIAL_ENGAGEMENT;
        }
        return EngagementType.valueOf(norm);
    }
}

