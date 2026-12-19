package com.bprr.lms.assessment;

import java.util.UUID;

public record CertificateIssued(UUID certificateId, UUID userId, UUID courseId, String serial, String courseTitle) {}
