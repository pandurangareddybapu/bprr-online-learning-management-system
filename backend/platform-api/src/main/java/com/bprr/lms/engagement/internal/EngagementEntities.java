package com.bprr.lms.engagement.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reviews")
class Review extends BaseEntity {
    enum Status { VISIBLE, HIDDEN }

    @Column(name = "course_id") UUID courseId;
    @Column(name = "user_id") UUID userId;
    short rating;
    String comment;
    @Enumerated(EnumType.STRING) Status status = Status.VISIBLE;
    @Column(name = "instructor_reply") String instructorReply;
    @Column(name = "replied_at") Instant repliedAt;

    protected Review() {}

    Review(UUID courseId, UUID userId) {
        this.courseId = courseId;
        this.userId = userId;
    }
}

@Entity
@Table(name = "announcements")
class Announcement extends BaseEntity {
    @Column(name = "course_id") UUID courseId;
    @Column(name = "author_id") UUID authorId;
    String title;
    String body;

    protected Announcement() {}

    Announcement(UUID courseId, UUID authorId, String title, String body) {
        this.courseId = courseId;
        this.authorId = authorId;
        this.title = title;
        this.body = body;
    }
}
