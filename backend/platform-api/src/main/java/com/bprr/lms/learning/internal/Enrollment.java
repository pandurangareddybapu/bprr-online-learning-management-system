package com.bprr.lms.learning.internal;

import com.bprr.lms.learning.EnrollmentSource;
import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "enrollments")
class Enrollment extends BaseEntity {
    enum Status { ACTIVE, COMPLETED, REVOKED }

    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "course_id")
    private UUID courseId;
    @Enumerated(EnumType.STRING)
    private EnrollmentSource source;
    @Column(name = "source_ref")
    private String sourceRef;
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;
    @Column(name = "progress_percent")
    private int progressPercent;
    @Column(name = "last_lesson_id")
    private UUID lastLessonId;
    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;
    @Column(name = "completed_at")
    private Instant completedAt;

    protected Enrollment() {}

    Enrollment(UUID userId, UUID courseId, EnrollmentSource source, String sourceRef) {
        this.userId = userId;
        this.courseId = courseId;
        this.source = source;
        this.sourceRef = sourceRef;
    }

    /** Owned access (purchase/bundle/admin/free) takes precedence over subscription-based access. */
    void regrant(EnrollmentSource newSource, String ref) {
        if (status == Status.REVOKED) status = completedAt != null ? Status.COMPLETED : Status.ACTIVE;
        if (source == EnrollmentSource.SUBSCRIPTION || newSource != EnrollmentSource.SUBSCRIPTION) {
            this.source = newSource;
            this.sourceRef = ref;
        }
    }

    void revoke() { status = Status.REVOKED; }

    void touch(UUID lessonId) {
        lastLessonId = lessonId;
        lastAccessedAt = Instant.now();
    }

    /** @return true when this update completed the course for the first time */
    boolean progress(int percent) {
        progressPercent = Math.clamp(percent, 0, 100);
        if (percent >= 100 && completedAt == null) {
            completedAt = Instant.now();
            if (status == Status.ACTIVE) status = Status.COMPLETED;
            return true;
        }
        return false;
    }

    UUID getUserId() { return userId; }
    UUID getCourseId() { return courseId; }
    EnrollmentSource getSource() { return source; }
    String getSourceRef() { return sourceRef; }
    Status getStatus() { return status; }
    int getProgressPercent() { return progressPercent; }
    UUID getLastLessonId() { return lastLessonId; }
    Instant getLastAccessedAt() { return lastAccessedAt; }
    Instant getCompletedAt() { return completedAt; }
}
