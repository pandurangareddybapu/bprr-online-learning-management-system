package com.bprr.lms.catalog;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface CatalogApi {
    Optional<CourseInfo> findCourse(UUID courseId);

    CourseInfo getCourse(UUID courseId);

    Map<UUID, CourseInfo> findCourses(Collection<UUID> courseIds);

    Optional<LessonInfo> findLesson(UUID lessonId);

    /** Ordered lessons of a course; when {@code readyOnly} is set, lessons not yet playable/complete are excluded. */
    List<LessonInfo> lessons(UUID courseId, boolean readyOnly);

    Optional<String> articleBody(UUID lessonId);

    /** Downloadable resources (media asset ids) attached to a lesson. */
    List<UUID> lessonResources(UUID lessonId);

    boolean isOwner(UUID courseId, UUID userId);

    void assertCanEdit(UUID courseId, UUID userId, boolean admin);

    void applyRatingStats(UUID courseId, double average, int count);

    void adjustEnrollmentCount(UUID courseId, int delta);
}
