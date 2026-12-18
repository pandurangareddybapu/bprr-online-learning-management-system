package com.bprr.lms.catalog.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "lessons")
class Lesson extends BaseEntity {
    enum Type { VIDEO, ARTICLE, QUIZ, RESOURCE }

    enum Status { DRAFT, PROCESSING, READY, FAILED }

    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "section_id")
    private UUID sectionId;
    private String title;
    @Enumerated(EnumType.STRING)
    private Type type;
    private int position;
    @Column(name = "is_preview")
    private boolean preview;
    @Column(name = "media_asset_id")
    private UUID mediaAssetId;
    @Column(name = "article_body")
    private String articleBody;
    @Column(name = "duration_seconds")
    private int durationSeconds;
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;

    protected Lesson() {}

    Lesson(UUID courseId, UUID sectionId, String title, Type type, int position) {
        this.courseId = courseId;
        this.sectionId = sectionId;
        this.title = title;
        this.type = type;
        this.position = position;
        if (type == Type.QUIZ) this.status = Status.READY; // content managed by the assessment module
    }

    void edit(String title, Boolean preview, String articleBody, Integer durationSeconds) {
        if (title != null) this.title = title;
        if (preview != null) this.preview = preview;
        if (articleBody != null && type == Type.ARTICLE) {
            this.articleBody = articleBody;
            this.status = articleBody.isBlank() ? Status.DRAFT : Status.READY;
            if (durationSeconds == null) this.durationSeconds = Math.max(60, articleBody.split("\\s+").length * 60 / 200); // ~200 wpm
        }
        if (durationSeconds != null && type != Type.VIDEO) this.durationSeconds = durationSeconds;
    }

    /** @return previously attached asset id (to be retired), if any */
    UUID attachMedia(UUID assetId) {
        UUID previous = this.mediaAssetId;
        this.mediaAssetId = assetId;
        this.status = Status.PROCESSING;
        return previous;
    }

    void mediaReady(int durationSeconds) {
        this.status = Status.READY;
        if (type == Type.VIDEO) this.durationSeconds = durationSeconds;
    }

    void mediaFailed() { this.status = Status.FAILED; }

    void moveTo(UUID sectionId, int position) {
        this.sectionId = sectionId;
        this.position = position;
    }

    UUID getCourseId() { return courseId; }
    UUID getSectionId() { return sectionId; }
    String getTitle() { return title; }
    Type getType() { return type; }
    int getPosition() { return position; }
    boolean isPreview() { return preview; }
    UUID getMediaAssetId() { return mediaAssetId; }
    String getArticleBody() { return articleBody; }
    int getDurationSeconds() { return durationSeconds; }
    Status getStatus() { return status; }
}
