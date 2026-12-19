package com.bprr.lms.catalog;

import java.io.Serializable;
import java.util.UUID;

/** @param ordinal 0-based position of the lesson within the whole course (sections then lessons) */
public record LessonInfo(UUID id, UUID courseId, UUID sectionId, String title, String type, int ordinal, boolean preview,
                         UUID mediaAssetId, int durationSeconds, String status) implements Serializable {
    public boolean ready() { return "READY".equals(status); }
    public boolean video() { return "VIDEO".equals(type); }
}
