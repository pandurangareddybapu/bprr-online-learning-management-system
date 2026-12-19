package com.bprr.lms.learning;

import java.util.UUID;

public record EnrollmentCreated(UUID enrollmentId, UUID userId, UUID courseId, String source) {}
