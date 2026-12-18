package com.bprr.lms.instructor;

import java.util.UUID;

public record InstructorRejected(UUID userId, String reason) {}
