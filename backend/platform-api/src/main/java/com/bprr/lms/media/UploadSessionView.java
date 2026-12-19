package com.bprr.lms.media;

import java.time.Instant;
import java.util.UUID;

public record UploadSessionView(UUID sessionId, UUID assetId, MediaKind kind, String status, long partSize, int totalParts,
                                long sizeBytes, Instant expiresAt) {}
