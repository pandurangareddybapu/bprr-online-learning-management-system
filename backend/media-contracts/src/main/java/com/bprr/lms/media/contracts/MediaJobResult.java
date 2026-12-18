package com.bprr.lms.media.contracts;

import java.util.List;
import java.util.UUID;

/** Message v1 returned by the media worker. The platform API owns all database state and applies results idempotently. */
public record MediaJobResult(
        int schemaVersion,
        UUID jobId,
        int attempt,
        UUID assetId,
        Status status,
        boolean retryable,
        String errorCode,
        String errorMessage,
        Probe probe,
        String masterPlaylistKey,
        String thumbnailKey,
        List<Rendition> renditions) {

    public enum Status { SUCCEEDED, FAILED }

    public record Probe(double durationSeconds, int width, int height, String videoCodec, String audioCodec, String detectedMimeType) {}

    public record Rendition(String name, int width, int height, int videoBitrateKbps, int audioBitrateKbps, String playlistKey) {}

    public static MediaJobResult failure(MediaJobRequest req, boolean retryable, String code, String message) {
        return new MediaJobResult(MediaJobRequest.CURRENT_SCHEMA, req.jobId(), req.attempt(), req.assetId(), Status.FAILED,
                retryable, code, message, null, null, null, List.of());
    }
}
