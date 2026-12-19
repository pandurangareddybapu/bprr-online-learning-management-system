package com.bprr.lms.catalog.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CategoryRepository extends JpaRepository<Category, UUID> {
    List<Category> findAllByOrderBySortOrderAscNameAsc();

    Optional<Category> findBySlug(String slug);
}

interface CourseRepository extends JpaRepository<Course, UUID> {
    Optional<Course> findBySlug(String slug);

    boolean existsBySlug(String slug);

    List<Course> findByIdIn(Collection<UUID> ids);

    Page<Course> findByInstructorId(UUID instructorId, Pageable pageable);

    Page<Course> findByInstructorIdAndStatus(UUID instructorId, Course.Status status, Pageable pageable);

    Page<Course> findByStatus(Course.Status status, Pageable pageable);

    @Modifying
    @Query("update Course c set c.ratingAvg = :avg, c.ratingCount = :count where c.id = :id")
    void updateRating(@Param("id") UUID id, @Param("avg") BigDecimal avg, @Param("count") int count);

    @Modifying
    @Query("update Course c set c.enrollmentCount = greatest(0, c.enrollmentCount + :delta) where c.id = :id")
    void adjustEnrollments(@Param("id") UUID id, @Param("delta") int delta);
}

interface SectionRepository extends JpaRepository<CourseSection, UUID> {
    List<CourseSection> findByCourseIdOrderByPositionAsc(UUID courseId);

    long countByCourseId(UUID courseId);
}

interface LessonRepository extends JpaRepository<Lesson, UUID> {
    List<Lesson> findByCourseId(UUID courseId);

    List<Lesson> findBySectionIdOrderByPositionAsc(UUID sectionId);

    Optional<Lesson> findByMediaAssetId(UUID mediaAssetId);

    long countBySectionId(UUID sectionId);
}

interface CourseResourceRepository extends JpaRepository<CourseResource, UUID> {
    List<CourseResource> findByLessonId(UUID lessonId);

    List<CourseResource> findByCourseId(UUID courseId);

    Optional<CourseResource> findByMediaAssetId(UUID mediaAssetId);
}

interface CourseVersionRepository extends JpaRepository<CourseVersion, UUID> {
    List<CourseVersion> findByCourseIdOrderByVersionNoDesc(UUID courseId);
}
