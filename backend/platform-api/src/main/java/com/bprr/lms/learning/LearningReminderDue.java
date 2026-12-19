package com.bprr.lms.learning;

import java.util.UUID;

/** Learner has not continued an in-progress course for about a week. */
public record LearningReminderDue(UUID userId, UUID courseId, int progressPercent) {}
