package com.bprr.lms.catalog.internal;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Response DTOs of the catalog module. */
final class CatalogViews {
    private CatalogViews() {}

    record CategoryView(UUID id, String slug, String name, UUID parentId) implements Serializable {}

    record CourseCard(UUID id, String slug, String title, String subtitle, UUID instructorId, String instructorName, String thumbnailUrl,
                      long priceMinor, String currency, String level, String language, double ratingAvg, int ratingCount,
                      int enrollmentCount, int durationSeconds, boolean subscriptionEligible) implements Serializable {}

    record LessonOutline(UUID id, String title, String type, int durationSeconds, boolean preview) implements Serializable {}

    record SectionOutline(UUID id, String title, List<LessonOutline> lessons) implements Serializable {}

    record InstructorBrief(UUID userId, String displayName, String headline, String avatarUrl) implements Serializable {}

    record CourseDetail(UUID id, String slug, String title, String subtitle, String description, String language, String level,
                        long priceMinor, String currency, boolean subscriptionEligible, String thumbnailUrl, UUID promoAssetId,
                        CategoryView category, InstructorBrief instructor, List<String> requirements, List<String> outcomes,
                        double ratingAvg, int ratingCount, int enrollmentCount, int durationSeconds, int lessonCount,
                        Instant publishedAt, Instant updatedAt, List<SectionOutline> sections) implements Serializable {}

    record StudioLesson(UUID id, String title, String type, int position, boolean preview, UUID mediaAssetId, String status,
                        int durationSeconds, String articleBody, List<StudioResource> resources) {}

    record StudioResource(UUID id, UUID mediaAssetId, String title) {}

    record StudioSection(UUID id, String title, int position, List<StudioLesson> lessons) {}

    record StudioCourse(UUID id, String slug, String title, String subtitle, String description, String language, String level,
                        UUID categoryId, long priceMinor, String currency, boolean subscriptionEligible, String status,
                        String rejectionReason, UUID thumbnailAssetId, String thumbnailUrl, UUID promoAssetId, List<String> requirements,
                        List<String> outcomes, int publishedVersion, Instant submittedAt, Instant publishedAt, int enrollmentCount,
                        double ratingAvg, int durationSeconds, Instant updatedAt, List<StudioSection> sections) {}

    record Readiness(boolean ready, List<String> problems) {}

    record VersionView(int version, Instant publishedAt) {}
}
