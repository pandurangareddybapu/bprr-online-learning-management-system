package com.bprr.lms.assessment;

import java.util.UUID;

public record SubmissionGraded(UUID submissionId, UUID userId, UUID courseId, String assessmentTitle, boolean passed, int percent) {}
