package com.bprr.lms.catalog.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "course_assets")
class CourseResource extends BaseEntity {
    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "lesson_id")
    private UUID lessonId;
    @Column(name = "media_asset_id")
    private UUID mediaAssetId;
    private String title;

    protected CourseResource() {}

    CourseResource(UUID courseId, UUID lessonId, UUID mediaAssetId, String title) {
        this.courseId = courseId;
        this.lessonId = lessonId;
        this.mediaAssetId = mediaAssetId;
        this.title = title;
    }

    UUID getCourseId() { return courseId; }
    UUID getLessonId() { return lessonId; }
    UUID getMediaAssetId() { return mediaAssetId; }
    String getTitle() { return title; }
}
