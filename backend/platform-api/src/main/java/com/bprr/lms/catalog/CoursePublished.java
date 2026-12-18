package com.bprr.lms.catalog;

import java.util.UUID;

public record CoursePublished(UUID courseId, UUID instructorId, String title, int version) {}
