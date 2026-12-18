package com.bprr.lms.learning.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "bookmarks")
class Bookmark extends BaseEntity {
    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "lesson_id")
    private UUID lessonId;
    @Column(name = "position_seconds")
    private int positionSeconds;
    private String note;

    protected Bookmark() {}

    Bookmark(UUID userId, UUID courseId, UUID lessonId, int positionSeconds, String note) {
        this.userId = userId;
        this.courseId = courseId;
        this.lessonId = lessonId;
        this.positionSeconds = positionSeconds;
        this.note = note;
    }

    UUID getUserId() { return userId; }
    UUID getCourseId() { return courseId; }
    UUID getLessonId() { return lessonId; }
    int getPositionSeconds() { return positionSeconds; }
    String getNote() { return note; }
}
