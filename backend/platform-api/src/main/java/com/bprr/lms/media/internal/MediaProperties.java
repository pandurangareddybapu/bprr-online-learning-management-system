package com.bprr.lms.media.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties("lms.media")
record MediaProperties(String messaging, long maxVideoBytes, long maxFileBytes, long instructorQuotaBytes, long partSizeBytes,
                       Duration uploadSessionTtl, Duration presignTtl, Duration playbackTokenTtl, String playbackSigningKey,
                       int jobMaxAttempts) {
    MediaProperties {
        if (playbackSigningKey == null || playbackSigningKey.length() < 32)
            throw new IllegalStateException("lms.media.playback-signing-key must be at least 32 characters");
        if (partSizeBytes < 5 * 1024 * 1024) throw new IllegalStateException("S3 multipart parts must be >= 5 MiB");
    }
}
