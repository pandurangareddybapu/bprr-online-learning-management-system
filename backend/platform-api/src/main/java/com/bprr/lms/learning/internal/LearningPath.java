package com.bprr.lms.learning.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "learning_paths")
class LearningPath extends BaseEntity {
    private String slug;
    private String title;
    private String description;
    private boolean published;

    @ElementCollection
    @CollectionTable(name = "learning_path_courses", joinColumns = @JoinColumn(name = "path_id"))
    @OrderColumn(name = "position")
    @Column(name = "course_id")
    private List<UUID> courseIds = new ArrayList<>();

    protected LearningPath() {}

    LearningPath(String slug, String title) {
        this.slug = slug;
        this.title = title;
    }

    void update(String title, String description, Boolean published, List<UUID> courseIds) {
        if (title != null) this.title = title;
        if (description != null) this.description = description;
        if (published != null) this.published = published;
        if (courseIds != null) {
            this.courseIds.clear();
            this.courseIds.addAll(courseIds);
        }
    }

    String getSlug() { return slug; }
    String getTitle() { return title; }
    String getDescription() { return description; }
    boolean isPublished() { return published; }
    List<UUID> getCourseIds() { return courseIds; }
}
