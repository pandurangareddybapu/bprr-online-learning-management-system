package com.bprr.lms.engagement;

import java.util.UUID;

public record AnnouncementPosted(UUID announcementId, UUID courseId, String courseTitle, String title) {}
