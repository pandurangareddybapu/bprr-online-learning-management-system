package com.bprr.lms.media;

import java.util.UUID;

public record MediaAssetFailed(UUID assetId, UUID ownerId, UUID courseId, MediaKind kind, String reason) {}
