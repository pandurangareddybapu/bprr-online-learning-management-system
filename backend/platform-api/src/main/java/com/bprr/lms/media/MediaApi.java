package com.bprr.lms.media;

import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface MediaApi {
    /** Caller must have verified that {@code ownerId} may attach media to {@code courseId}. */
    UploadSessionView createUploadSession(UUID ownerId, UUID courseId, MediaKind kind, String filename, String contentType, long sizeBytes);

    Optional<MediaAssetInfo> find(UUID assetId);

    Map<UUID, MediaAssetInfo> findAll(Collection<UUID> assetIds);

    /** Caller must have verified the user's entitlement (or that the lesson is a free preview). */
    PlaybackGrant issuePlayback(UUID assetId, UUID userId);

    /** Short-lived download URL for a READY downloadable resource. Caller must have verified entitlement. */
    String presignDownload(UUID assetId, Duration ttl);

    /** Public URL for an image asset or a video's poster thumbnail. */
    String publicImageUrl(UUID assetId);

    void retire(UUID assetId);
}
