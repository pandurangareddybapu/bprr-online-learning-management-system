package com.bprr.lms.catalog.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import com.bprr.lms.shared.error.ApiException;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "courses")
class Course extends BaseEntity {
    enum Status { DRAFT, IN_REVIEW, PUBLISHED, REJECTED, ARCHIVED }

    enum Level { BEGINNER, INTERMEDIATE, ADVANCED, ALL_LEVELS }

    @Column(name = "instructor_id")
    private UUID instructorId;
    @Column(name = "category_id")
    private UUID categoryId;
    private String slug;
    private String title;
    private String subtitle;
    private String description;
    private String language = "en";
    @Enumerated(EnumType.STRING)
    private Level level = Level.ALL_LEVELS;
    @Column(name = "price_minor")
    private long priceMinor;
    private String currency = "INR";
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;
    @Column(name = "subscription_eligible")
    private boolean subscriptionEligible;
    @Column(name = "thumbnail_asset_id")
    private UUID thumbnailAssetId;
    @Column(name = "promo_asset_id")
    private UUID promoAssetId;
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> requirements = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> outcomes = new ArrayList<>();
    @Column(name = "rejection_reason")
    private String rejectionReason;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(name = "published_version")
    private int publishedVersion;
    @Column(name = "rating_avg")
    private BigDecimal ratingAvg = BigDecimal.ZERO;
    @Column(name = "rating_count")
    private int ratingCount;
    @Column(name = "enrollment_count")
    private int enrollmentCount;
    @Column(name = "duration_seconds")
    private int durationSeconds;

    protected Course() {}

    Course(UUID instructorId, String slug, String title) {
        this.instructorId = instructorId;
        this.slug = slug;
        this.title = title;
    }

    void edit(String title, String subtitle, String description, String language, Level level, UUID categoryId, Long priceMinor,
              Boolean subscriptionEligible, List<String> requirements, List<String> outcomes) {
        if (status == Status.IN_REVIEW) throw ApiException.rule("in_review", "Course is under review and cannot be edited");
        if (status == Status.ARCHIVED) throw ApiException.rule("archived", "Archived courses cannot be edited");
        if (title != null) this.title = title;
        if (subtitle != null) this.subtitle = subtitle;
        if (description != null) this.description = description;
        if (language != null) this.language = language;
        if (level != null) this.level = level;
        if (categoryId != null) this.categoryId = categoryId;
        if (priceMinor != null) this.priceMinor = priceMinor;
        if (subscriptionEligible != null) this.subscriptionEligible = subscriptionEligible;
        if (requirements != null) this.requirements = new ArrayList<>(requirements);
        if (outcomes != null) this.outcomes = new ArrayList<>(outcomes);
    }

    void submit() {
        if (status != Status.DRAFT && status != Status.REJECTED)
            throw ApiException.rule("invalid_state", "Only draft or rejected courses can be submitted (current: " + status + ")");
        status = Status.IN_REVIEW;
        submittedAt = Instant.now();
        rejectionReason = null;
    }

    void approve() {
        if (status != Status.IN_REVIEW) throw ApiException.rule("invalid_state", "Course is not in review");
        status = Status.PUBLISHED;
        publishedVersion++;
        if (publishedAt == null) publishedAt = Instant.now();
    }

    void reject(String reason) {
        if (status != Status.IN_REVIEW) throw ApiException.rule("invalid_state", "Course is not in review");
        status = Status.REJECTED;
        rejectionReason = reason;
    }

    void unpublish(String reason) {
        if (status != Status.PUBLISHED) throw ApiException.rule("invalid_state", "Course is not published");
        status = Status.ARCHIVED;
        rejectionReason = reason;
    }

    /** Archived courses can be returned to draft and resubmitted. Existing learners keep access throughout. */
    void reopen() {
        if (status != Status.ARCHIVED) throw ApiException.rule("invalid_state", "Only archived courses can be reopened");
        status = Status.DRAFT;
    }

    void setThumbnail(UUID assetId) { this.thumbnailAssetId = assetId; }
    void setPromo(UUID assetId) { this.promoAssetId = assetId; }
    void setDuration(int seconds) { this.durationSeconds = seconds; }

    UUID getInstructorId() { return instructorId; }
    UUID getCategoryId() { return categoryId; }
    String getSlug() { return slug; }
    String getTitle() { return title; }
    String getSubtitle() { return subtitle; }
    String getDescription() { return description; }
    String getLanguage() { return language; }
    Level getLevel() { return level; }
    long getPriceMinor() { return priceMinor; }
    String getCurrency() { return currency; }
    Status getStatus() { return status; }
    boolean isSubscriptionEligible() { return subscriptionEligible; }
    UUID getThumbnailAssetId() { return thumbnailAssetId; }
    UUID getPromoAssetId() { return promoAssetId; }
    List<String> getRequirements() { return requirements; }
    List<String> getOutcomes() { return outcomes; }
    String getRejectionReason() { return rejectionReason; }
    Instant getSubmittedAt() { return submittedAt; }
    Instant getPublishedAt() { return publishedAt; }
    int getPublishedVersion() { return publishedVersion; }
    BigDecimal getRatingAvg() { return ratingAvg; }
    int getRatingCount() { return ratingCount; }
    int getEnrollmentCount() { return enrollmentCount; }
    int getDurationSeconds() { return durationSeconds; }
}
