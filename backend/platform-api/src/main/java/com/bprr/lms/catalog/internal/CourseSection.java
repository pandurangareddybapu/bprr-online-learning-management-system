package com.bprr.lms.catalog.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.UUID;

@Entity
@Table(name = "course_sections")
class CourseSection extends BaseEntity {
    @Column(name = "course_id")
    private UUID courseId;
    private String title;
    private int position;

    protected CourseSection() {}

    CourseSection(UUID courseId, String title, int position) {
        this.courseId = courseId;
        this.title = title;
        this.position = position;
    }

    void rename(String title) { this.title = title; }
    void moveTo(int position) { this.position = position; }

    UUID getCourseId() { return courseId; }
    String getTitle() { return title; }
    int getPosition() { return position; }
}
