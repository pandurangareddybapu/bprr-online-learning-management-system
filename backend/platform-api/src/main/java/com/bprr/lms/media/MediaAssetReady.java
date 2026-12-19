package com.bprr.lms.media;

import java.util.UUID;

public record MediaAssetReady(UUID assetId, UUID ownerId, UUID courseId, MediaKind kind, int durationSeconds) {}
