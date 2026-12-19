package com.bprr.lms.learning;

import java.util.UUID;

public record EnrollmentRevoked(UUID userId, UUID courseId, String reason) {}
