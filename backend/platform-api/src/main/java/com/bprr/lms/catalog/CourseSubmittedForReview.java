package com.bprr.lms.catalog;

import java.util.UUID;

public record CourseSubmittedForReview(UUID courseId, UUID instructorId, String title) {}
