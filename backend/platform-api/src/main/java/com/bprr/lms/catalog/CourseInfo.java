package com.bprr.lms.catalog;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

public record CourseInfo(UUID id, String slug, String title, UUID instructorId, UUID categoryId, long priceMinor, String currency,
                         String status, boolean subscriptionEligible, String thumbnailUrl, String level, String language,
                         int durationSeconds, Instant publishedAt) implements Serializable {
    public boolean published() { return "PUBLISHED".equals(status); }
    public boolean free() { return priceMinor == 0; }
}
