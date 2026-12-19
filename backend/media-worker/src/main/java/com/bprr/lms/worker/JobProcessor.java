package com.bprr.lms.worker;

import com.bprr.lms.media.contracts.FileSignatures;
import com.bprr.lms.media.contracts.MediaJobRequest;
import com.bprr.lms.media.contracts.MediaJobResult;
import com.bprr.lms.media.contracts.MediaJobType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Processes one job: download -> signature check -> malware scan -> probe/validate -> transcode ladder -> thumbnail -> master
 * playlist -> upload. Output keys are deterministic, so re-processing the same job is idempotent (outputs are overwritten).
 */
@Service
public class JobProcessor {
    private static final Logger log = LoggerFactory.getLogger(JobProcessor.class);
    private final WorkerStorage storage;
    private final Ffmpeg ffmpeg;
    private final MalwareScanner scanner;
    private final WorkerProperties props;
    private final MeterRegistry meters;

    public JobProcessor(WorkerStorage storage, Ffmpeg ffmpeg, MalwareScanner scanner, WorkerProperties props, MeterRegistry meters) {
        this.storage = storage;
        this.ffmpeg = ffmpeg;
        this.scanner = scanner;
        this.props = props;
        this.meters = meters;
    }

    public MediaJobResult process(MediaJobRequest req) {
        if (req.schemaVersion() != MediaJobRequest.CURRENT_SCHEMA)
            return MediaJobResult.failure(req, false, "unsupported_schema", "Unsupported message schema " + req.schemaVersion());
        Timer.Sample sample = Timer.start(meters);
        Path dir = null;
        try {
            Files.createDirectories(props.workDir());
            dir = Files.createTempDirectory(props.workDir(), "job-" + req.jobId() + "-");
            Path source = dir.resolve("source");
            storage.download(req.sourceKey(), source);

            byte[] head;
            try (InputStream in = Files.newInputStream(source)) {
                head = in.readNBytes(64);
            }
            String detected = FileSignatures.detect(head).orElseThrow(() -> new Ffmpeg.MediaRejected("unknown_format", "Unrecognised file format"));
            if (!FileSignatures.compatible(req.contentType(), detected))
                throw new Ffmpeg.MediaRejected("type_mismatch", "Content does not match declared type " + req.contentType());

            var verdict = scanner.scan(source);
            if (!verdict.clean()) {
                meters.counter("lms.worker.malware_detected").increment();
                throw new Ffmpeg.MediaRejected("malware_detected", "File rejected by malware scan (" + verdict.signature() + ")");
            }

            MediaJobResult result = req.type() == MediaJobType.TRANSCODE_VIDEO ? transcode(req, source, dir, detected)
                    : new MediaJobResult(MediaJobRequest.CURRENT_SCHEMA, req.jobId(), req.attempt(), req.assetId(), MediaJobResult.Status.SUCCEEDED,
                    false, null, null, new MediaJobResult.Probe(0, 0, 0, null, null, detected), null, null, List.of());
            meters.counter("lms.worker.jobs", "result", "succeeded", "type", req.type().name()).increment();
            return result;
        } catch (Ffmpeg.MediaRejected e) {
            meters.counter("lms.worker.jobs", "result", "rejected", "type", req.type().name()).increment();
            log.info("Job {} rejected: {} {}", req.jobId(), e.code, e.getMessage());
            return MediaJobResult.failure(req, false, e.code, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return MediaJobResult.failure(req, true, "interrupted", "Worker shutting down");
        } catch (Exception e) {
            meters.counter("lms.worker.jobs", "result", "error", "type", req.type().name()).increment();
            log.warn("Job {} failed with a transient error", req.jobId(), e);
            return MediaJobResult.failure(req, true, "transient_error", e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            sample.stop(meters.timer("lms.worker.job.duration", "type", req.type().name()));
            deleteQuietly(dir);
        }
    }

    private MediaJobResult transcode(MediaJobRequest req, Path source, Path dir, String detected) throws IOException, InterruptedException {
        Ffmpeg.Probe probe = ffmpeg.probe(source);
        if (probe.durationSeconds() <= 0) throw new Ffmpeg.MediaRejected("empty_media", "Video has no duration");
        if (probe.durationSeconds() > props.maxDurationSeconds())
            throw new Ffmpeg.MediaRejected("too_long", "Video exceeds the maximum duration of " + props.maxDurationSeconds() + "s");
        if (probe.width() < 160 || probe.height() < 120) throw new Ffmpeg.MediaRejected("too_small", "Video resolution is too small");
        if (probe.height() > 4320) throw new Ffmpeg.MediaRejected("too_large", "Video resolution exceeds 8K");

        String prefix = req.outputPrefix().endsWith("/") ? req.outputPrefix() : req.outputPrefix() + "/";
        Path out = dir.resolve("out");
        List<MediaJobResult.Rendition> renditions = new ArrayList<>();
        StringBuilder master = new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-INDEPENDENT-SEGMENTS\n");
        for (Ffmpeg.Rung rung : Ffmpeg.ladderFor(probe.height(), props.maxHeight())) {
            Path rdir = out.resolve(rung.name());
            ffmpeg.transcodeHls(source, probe, rung, rdir);
            int width = (int) Math.round(probe.width() * (rung.height() / (double) probe.height()));
            width -= width % 2;
            int bandwidth = (rung.videoKbps() + (probe.hasAudio() ? rung.audioKbps() : 0)) * 1100; // +10% container overhead
            master.append("#EXT-X-STREAM-INF:BANDWIDTH=").append(bandwidth).append(",RESOLUTION=").append(width).append('x').append(rung.height())
                    .append(",CODECS=\"avc1.4d401f").append(probe.hasAudio() ? ",mp4a.40.2" : "").append("\"\n").append(rung.name()).append("/index.m3u8\n");
            renditions.add(new MediaJobResult.Rendition(rung.name(), width, rung.height(), rung.videoKbps(), probe.hasAudio() ? rung.audioKbps() : 0,
                    prefix + rung.name() + "/index.m3u8"));
        }
        Files.writeString(out.resolve("master.m3u8"), master.toString(), StandardCharsets.UTF_8);
        Path thumb = out.resolve("thumbnail.jpg");
        ffmpeg.thumbnail(source, Math.min(probe.durationSeconds() * 0.1, 30), thumb);

        // Upload segments first and the master playlist last, so a visible master always references complete renditions.
        try (Stream<Path> files = Files.walk(out)) {
            for (Path f : files.filter(Files::isRegularFile).filter(f -> !f.getFileName().toString().equals("master.m3u8")).toList()) {
                String rel = out.relativize(f).toString().replace('\\', '/');
                storage.upload(f, prefix + rel, contentType(rel));
            }
        }
        storage.upload(out.resolve("master.m3u8"), prefix + "master.m3u8", "application/vnd.apple.mpegurl");
        return new MediaJobResult(MediaJobRequest.CURRENT_SCHEMA, req.jobId(), req.attempt(), req.assetId(), MediaJobResult.Status.SUCCEEDED, false,
                null, null, new MediaJobResult.Probe(probe.durationSeconds(), probe.width(), probe.height(), probe.videoCodec(), probe.audioCodec(), detected),
                prefix + "master.m3u8", prefix + "thumbnail.jpg", renditions);
    }

    private static String contentType(String name) {
        if (name.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (name.endsWith(".ts")) return "video/mp2t";
        if (name.endsWith(".jpg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) return;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // temp dir cleanup is best effort
        }
    }
}
