package com.bprr.lms.engagement.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

interface ReviewRepository extends JpaRepository<Review, UUID> {
    Optional<Review> findByCourseIdAndUserId(UUID courseId, UUID userId);

    Page<Review> findByCourseIdAndStatus(UUID courseId, Review.Status status, Pageable pageable);

    @Query("select coalesce(avg(r.rating), 0), count(r) from Review r where r.courseId = :courseId and r.status = com.bprr.lms.engagement.internal.Review.Status.VISIBLE")
    Object[] stats(@Param("courseId") UUID courseId);
}

interface AnnouncementRepository extends JpaRepository<Announcement, UUID> {
    Page<Announcement> findByCourseId(UUID courseId, Pageable pageable);
}
