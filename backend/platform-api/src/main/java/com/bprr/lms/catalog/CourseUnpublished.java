package com.bprr.lms.catalog;

import java.util.UUID;

public record CourseUnpublished(UUID courseId, UUID instructorId, String title, String reason) {}
