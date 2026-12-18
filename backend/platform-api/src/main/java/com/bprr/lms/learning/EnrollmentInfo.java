package com.bprr.lms.learning;

import java.time.Instant;
import java.util.UUID;

public record EnrollmentInfo(UUID id, UUID userId, UUID courseId, EnrollmentSource source, String status, int progressPercent,
                             UUID lastLessonId, Instant lastAccessedAt, Instant completedAt, Instant enrolledAt) {}
