package com.bprr.lms.media;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Short-lived, user-bound access to an HLS stream. URLs carry a signed token; storage paths remain private. */
public record PlaybackGrant(UUID assetId, String manifestUrl, String thumbnailUrl, Instant expiresAt, int durationSeconds,
                            List<Caption> captions) {
    public record Caption(String language, String label, String url, boolean isDefault) {}
}
