package com.bprr.lms.worker;

import com.bprr.lms.media.contracts.MediaJobRequest;
import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.contracts.MediaJobType;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Runs the real FFmpeg pipeline against a generated clip. Skipped automatically where ffmpeg is not installed. */
class JobProcessorTest {
    @TempDir Path tmp;
    Path storageRoot;
    JobProcessor processor;

    @BeforeEach
    void setUp() throws Exception {
        storageRoot = Files.createDirectories(tmp.resolve("storage"));
        var props = new WorkerProperties(tmp.resolve("work"), "ffmpeg", "ffprobe", Duration.ofMinutes(2), 3600, 1080, 2, "ultrafast",
                new WorkerProperties.Storage("local", null, null, null, null, null, storageRoot),
                new WorkerProperties.Clamav(false, null, 0, Duration.ofSeconds(5)));
        processor = new JobProcessor(new StorageAdapters.LocalStorage(storageRoot), new Ffmpeg(props, JsonMapper.builder().build()),
                new MalwareScanner(props), props, new SimpleMeterRegistry());
    }

    static boolean ffmpegAvailable() {
        try {
            Process p = new ProcessBuilder("ffmpeg", "-version").redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            return p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    MediaJobRequest request(UUID asset, String key, String type, MediaJobType jobType) {
        return new MediaJobRequest(1, UUID.randomUUID(), 1, asset, jobType, key, type, "hls/" + asset + "/");
    }

    @Test
    void transcodesToAdaptiveHls() throws Exception {
        assumeTrue(ffmpegAvailable(), "ffmpeg not installed");
        Path src = storageRoot.resolve("originals/clip");
        Files.createDirectories(src.getParent());
        Process gen = new ProcessBuilder("ffmpeg", "-hide_banner", "-y", "-f", "lavfi", "-i", "testsrc=size=854x480:rate=24:duration=4",
                "-f", "lavfi", "-i", "sine=frequency=440:duration=4", "-c:v", "libx264", "-c:a", "aac", "-shortest", "-f", "mp4", src.toString())
                .redirectErrorStream(true).start();
        gen.getInputStream().readAllBytes();
        assertThat(gen.waitFor()).isZero();

        UUID asset = UUID.randomUUID();
        MediaJobResult r = processor.process(request(asset, "originals/clip", "video/mp4", MediaJobType.TRANSCODE_VIDEO));

        assertThat(r.status()).as(r.errorMessage()).isEqualTo(MediaJobResult.Status.SUCCEEDED);
        assertThat(r.probe().durationSeconds()).isBetween(3.5, 4.5);
        assertThat(r.renditions()).extracting(MediaJobResult.Rendition::name).containsExactly("480p", "360p"); // no upscaling
        String master = Files.readString(storageRoot.resolve("hls/" + asset + "/master.m3u8"));
        assertThat(master).contains("480p/index.m3u8").contains("RESOLUTION=854x480").contains("mp4a.40.2");
        assertThat(Files.readString(storageRoot.resolve("hls/" + asset + "/360p/index.m3u8"))).contains("#EXT-X-ENDLIST").contains("seg_00000.ts");
        assertThat(storageRoot.resolve("hls/" + asset + "/thumbnail.jpg")).exists();

        // Idempotent re-delivery overwrites the same keys and succeeds again.
        assertThat(processor.process(request(asset, "originals/clip", "video/mp4", MediaJobType.TRANSCODE_VIDEO)).status())
                .isEqualTo(MediaJobResult.Status.SUCCEEDED);
    }

    @Test
    void rejectsCorruptMediaWithoutRetry() throws Exception {
        assumeTrue(ffmpegAvailable(), "ffmpeg not installed");
        Path src = storageRoot.resolve("originals/bad");
        Files.createDirectories(src.getParent());
        byte[] fake = new byte[4096];
        System.arraycopy(new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'}, 0, fake, 0, 12);
        Files.write(src, fake);
        MediaJobResult r = processor.process(request(UUID.randomUUID(), "originals/bad", "video/mp4", MediaJobType.TRANSCODE_VIDEO));
        assertThat(r.status()).isEqualTo(MediaJobResult.Status.FAILED);
        assertThat(r.retryable()).isFalse();
    }

    @Test
    void rejectsDisguisedFilesBeforeDecoding() throws Exception {
        Path src = storageRoot.resolve("originals/script");
        Files.createDirectories(src.getParent());
        Files.writeString(src, "#!/bin/sh\nrm -rf /\n");
        MediaJobResult r = processor.process(request(UUID.randomUUID(), "originals/script", "video/mp4", MediaJobType.TRANSCODE_VIDEO));
        assertThat(r.errorCode()).isEqualTo("unknown_format");
        assertThat(r.retryable()).isFalse();
    }

    @Test
    void missingSourceIsRetryable() {
        MediaJobResult r = processor.process(request(UUID.randomUUID(), "originals/missing", "video/mp4", MediaJobType.TRANSCODE_VIDEO));
        assertThat(r.retryable()).isTrue();
    }

    @Test
    void ladderNeverUpscales() {
        assertThat(Ffmpeg.ladderFor(2160, 1080)).extracting(Ffmpeg.Rung::name).containsExactly("1080p", "720p", "480p", "360p");
        assertThat(Ffmpeg.ladderFor(240, 1080)).extracting(Ffmpeg.Rung::height).containsExactly(240);
    }
}
