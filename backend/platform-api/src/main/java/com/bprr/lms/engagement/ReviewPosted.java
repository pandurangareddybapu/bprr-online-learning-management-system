package com.bprr.lms.engagement;

import java.util.UUID;

public record ReviewPosted(UUID reviewId, UUID courseId, UUID instructorId, String courseTitle, int rating) {}
