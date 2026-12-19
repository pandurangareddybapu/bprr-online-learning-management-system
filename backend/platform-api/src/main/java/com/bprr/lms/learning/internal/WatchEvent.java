package com.bprr.lms.learning.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "watch_events")
class WatchEvent {
    @Id
    private UUID id;
    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "lesson_id")
    private UUID lessonId;
    @Column(name = "instructor_id")
    private UUID instructorId;
    @Column(name = "session_id")
    private String sessionId;
    @Column(name = "event_type")
    private String eventType;
    @Column(name = "position_seconds")
    private int positionSeconds;
    @Column(name = "watched_seconds")
    private int watchedSeconds;
    @Column(name = "occurred_at")
    private Instant occurredAt;
    @Column(name = "received_at")
    private Instant receivedAt;

    protected WatchEvent() {}

    WatchEvent(UUID id, UUID userId, UUID courseId, UUID lessonId, UUID instructorId, String sessionId, String eventType, int position,
               int watched, Instant occurredAt) {
        this.id = id;
        this.userId = userId;
        this.courseId = courseId;
        this.lessonId = lessonId;
        this.instructorId = instructorId;
        this.sessionId = sessionId;
        this.eventType = eventType;
        this.positionSeconds = position;
        this.watchedSeconds = watched;
        this.occurredAt = occurredAt;
        this.receivedAt = Instant.now();
    }
}
