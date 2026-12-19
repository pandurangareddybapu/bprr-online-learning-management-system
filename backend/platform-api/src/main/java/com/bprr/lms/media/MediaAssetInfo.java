package com.bprr.lms.media;

import java.io.Serializable;
import java.util.UUID;

public record MediaAssetInfo(UUID id, UUID ownerId, UUID courseId, MediaKind kind, String status, String originalFilename,
                             String contentType, long sizeBytes, int durationSeconds, String failureReason) implements Serializable {
    public boolean ready() { return "READY".equals(status); }
}
