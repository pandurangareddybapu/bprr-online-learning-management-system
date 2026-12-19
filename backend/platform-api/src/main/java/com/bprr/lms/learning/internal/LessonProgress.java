package com.bprr.lms.learning.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lesson_progress")
class LessonProgress extends BaseEntity {
    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "lesson_id")
    private UUID lessonId;
    @Column(name = "position_seconds")
    private int positionSeconds;
    @Column(name = "watched_seconds")
    private int watchedSeconds;
    private boolean completed;
    @Column(name = "completed_at")
    private Instant completedAt;

    protected LessonProgress() {}

    LessonProgress(UUID userId, UUID courseId, UUID lessonId) {
        this.userId = userId;
        this.courseId = courseId;
        this.lessonId = lessonId;
    }

    /** @return true if the lesson became completed with this update */
    boolean update(int position, int watchedDelta, boolean complete) {
        this.positionSeconds = Math.max(0, position);
        this.watchedSeconds += Math.clamp(watchedDelta, 0, 120);
        if (complete && !completed) {
            completed = true;
            completedAt = Instant.now();
            return true;
        }
        return false;
    }

    UUID getLessonId() { return lessonId; }
    int getPositionSeconds() { return positionSeconds; }
    int getWatchedSeconds() { return watchedSeconds; }
    boolean isCompleted() { return completed; }
}
