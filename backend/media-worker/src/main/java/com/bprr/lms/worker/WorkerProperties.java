package com.bprr.lms.worker;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

@ConfigurationProperties("worker")
public record WorkerProperties(Path workDir, String ffmpeg, String ffprobe, Duration ffmpegTimeout, int maxDurationSeconds, int maxHeight,
                               int segmentSeconds, String x264Preset, Storage storage, Clamav clamav) {
    public record Storage(String type, String endpoint, String region, String bucket, String accessKey, String secretKey, Path localRoot) {}

    public record Clamav(boolean enabled, String host, int port, Duration timeout) {}
}
