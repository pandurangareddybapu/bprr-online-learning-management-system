package com.bprr.lms.media.contracts;

import java.util.UUID;

/**
 * Message v1 sent to the media worker. Handlers must be idempotent: the same jobId/attempt may be delivered more than once.
 *
 * @param schemaVersion  contract version, currently 1
 * @param jobId          processing job id (also the idempotency key together with attempt)
 * @param attempt        1-based attempt number
 * @param assetId        media asset id; outputs are written under {@code hls/{assetId}/}
 * @param type           job type
 * @param sourceKey      object-storage key of the private original upload
 * @param contentType    declared content type
 * @param outputPrefix   object-storage prefix where outputs must be written
 */
public record MediaJobRequest(
        int schemaVersion,
        UUID jobId,
        int attempt,
        UUID assetId,
        MediaJobType type,
        String sourceKey,
        String contentType,
        String outputPrefix) {

    public static final int CURRENT_SCHEMA = 1;
}
