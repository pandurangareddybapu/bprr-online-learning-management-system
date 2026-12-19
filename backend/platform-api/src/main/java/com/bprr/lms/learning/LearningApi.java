package com.bprr.lms.learning;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface LearningApi {
    /** Idempotent per (user, course, source, sourceRef). Upgrades a subscription-based enrollment to owned access. */
    void grantAccess(UUID userId, UUID courseId, EnrollmentSource source, String sourceRef);

    /** Revokes the entitlement identified by its source reference (e.g. refunded order item). */
    void revokeAccess(UUID userId, UUID courseId, String sourceRef, String reason);

    boolean hasAccess(UUID userId, UUID courseId);

    Optional<EnrollmentInfo> enrollment(UUID userId, UUID courseId);

    /** True when every currently published lesson of the course is completed by the user. */
    boolean allLessonsCompleted(UUID userId, UUID courseId);

    List<UUID> activeLearners(UUID courseId, int limit);

    /** Watch seconds of subscription-sourced enrollments per instructor in [from, to), for subscription revenue share. */
    Map<UUID, Long> subscriptionWatchSecondsByInstructor(Instant from, Instant to);
}
