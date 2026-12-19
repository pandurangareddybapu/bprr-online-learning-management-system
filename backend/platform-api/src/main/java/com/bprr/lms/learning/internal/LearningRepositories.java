package com.bprr.lms.learning.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface EnrollmentRepository extends JpaRepository<Enrollment, UUID> {
    Optional<Enrollment> findByUserIdAndCourseId(UUID userId, UUID courseId);

    Page<Enrollment> findByUserIdAndStatusIn(UUID userId, List<Enrollment.Status> statuses, Pageable pageable);

    @Query("select e.userId from Enrollment e where e.courseId = :courseId and e.status <> com.bprr.lms.learning.internal.Enrollment.Status.REVOKED")
    List<UUID> learners(@Param("courseId") UUID courseId, Pageable pageable);

    @Query("select e from Enrollment e where e.status = com.bprr.lms.learning.internal.Enrollment.Status.ACTIVE and e.lastAccessedAt < :before and e.lastAccessedAt > :after")
    List<Enrollment> inactiveBetween(@Param("after") Instant after, @Param("before") Instant before, Pageable pageable);
}

interface EntitlementRepository extends JpaRepository<Entitlement, UUID> {
    List<Entitlement> findByUserIdAndCourseId(UUID userId, UUID courseId);
}

interface LessonProgressRepository extends JpaRepository<LessonProgress, UUID> {
    Optional<LessonProgress> findByUserIdAndLessonId(UUID userId, UUID lessonId);

    List<LessonProgress> findByUserIdAndCourseId(UUID userId, UUID courseId);
}

interface WatchEventRepository extends JpaRepository<WatchEvent, UUID> {
    @org.springframework.data.jpa.repository.Modifying
    @Query(value = "delete from watch_events where id in (select id from watch_events where occurred_at < :before limit 10000)", nativeQuery = true)
    int purgeBatch(@Param("before") Instant before);

    @Query(value = """
            select w.instructor_id as instructor, sum(w.watched_seconds) as seconds
            from watch_events w join enrollments e on e.user_id = w.user_id and e.course_id = w.course_id
            where e.source = 'SUBSCRIPTION' and w.occurred_at >= :from and w.occurred_at < :to
            group by w.instructor_id
            """, nativeQuery = true)
    List<Object[]> subscriptionSecondsByInstructor(@Param("from") Instant from, @Param("to") Instant to);
}

interface BookmarkRepository extends JpaRepository<Bookmark, UUID> {
    List<Bookmark> findByUserIdAndCourseIdOrderByCreatedAtDesc(UUID userId, UUID courseId);
}

interface LearningPathRepository extends JpaRepository<LearningPath, UUID> {
    Optional<LearningPath> findBySlug(String slug);

    List<LearningPath> findByPublishedTrueOrderByTitleAsc();
}
