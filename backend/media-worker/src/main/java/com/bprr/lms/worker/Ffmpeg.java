package com.bprr.lms.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Thin, timeout-bounded wrapper around ffprobe/ffmpeg processes. Inputs are restricted to local files. */
@Component
public class Ffmpeg {
    private static final Logger log = LoggerFactory.getLogger(Ffmpeg.class);
    private final WorkerProperties props;
    private final ObjectMapper json;

    public Ffmpeg(WorkerProperties props, ObjectMapper json) {
        this.props = props;
        this.json = json;
    }

    public record Probe(double durationSeconds, int width, int height, String videoCodec, String audioCodec, String formatName) {
        boolean hasAudio() { return audioCodec != null; }
    }

    public record Rung(String name, int height, int videoKbps, int audioKbps) {}

    /** Default adaptive-bitrate ladder; only rungs at or below the source height are produced (no upscaling). */
    static final List<Rung> LADDER = List.of(new Rung("1080p", 1080, 5000, 160), new Rung("720p", 720, 2800, 128),
            new Rung("480p", 480, 1400, 128), new Rung("360p", 360, 800, 96));

    static List<Rung> ladderFor(int sourceHeight, int maxHeight) {
        int cap = Math.min(sourceHeight, maxHeight);
        List<Rung> out = new ArrayList<>(LADDER.stream().filter(r -> r.height() <= cap).toList());
        if (out.isEmpty()) out.add(new Rung(cap + "p", cap - (cap % 2), 600, 96)); // tiny sources: single rung at native size
        return out;
    }

    public Probe probe(Path input) throws IOException, InterruptedException {
        String out = run(List.of(props.ffprobe(), "-v", "error", "-protocol_whitelist", "file", "-print_format", "json",
                "-show_format", "-show_streams", input.toString()), input.getParent());
        JsonNode root = json.readTree(out);
        JsonNode video = null, audio = null;
        for (JsonNode s : root.path("streams")) {
            if (video == null && "video".equals(s.path("codec_type").asString()) && !s.path("disposition").path("attached_pic").asBoolean()) video = s;
            if (audio == null && "audio".equals(s.path("codec_type").asString())) audio = s;
        }
        if (video == null) throw new MediaRejected("no_video_stream", "File contains no video stream");
        double duration = root.path("format").path("duration").asDouble(video.path("duration").asDouble(0));
        return new Probe(duration, video.path("width").asInt(), video.path("height").asInt(), video.path("codec_name").asString(),
                audio == null ? null : audio.path("codec_name").asString(), root.path("format").path("format_name").asString());
    }

    public void transcodeHls(Path input, Probe probe, Rung rung, Path outDir) throws IOException, InterruptedException {
        Files.createDirectories(outDir);
        List<String> cmd = new ArrayList<>(List.of(props.ffmpeg(), "-hide_banner", "-nostdin", "-y", "-protocol_whitelist", "file",
                "-i", input.toString(), "-map", "0:v:0"));
        if (probe.hasAudio()) cmd.addAll(List.of("-map", "0:a:0"));
        cmd.addAll(List.of("-vf", "scale=-2:" + rung.height(), "-c:v", "libx264", "-preset", props.x264Preset(), "-profile:v", "main",
                "-crf", "21", "-maxrate", rung.videoKbps() + "k", "-bufsize", (rung.videoKbps() * 2) + "k", "-pix_fmt", "yuv420p",
                "-g", "48", "-keyint_min", "48", "-sc_threshold", "0"));
        if (probe.hasAudio()) cmd.addAll(List.of("-c:a", "aac", "-b:a", rung.audioKbps() + "k", "-ac", "2"));
        else cmd.add("-an");
        cmd.addAll(List.of("-f", "hls", "-hls_time", String.valueOf(props.segmentSeconds()), "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments", "-hls_segment_filename", outDir.resolve("seg_%05d.ts").toString(),
                outDir.resolve("index.m3u8").toString()));
        run(cmd, outDir);
    }

    public void thumbnail(Path input, double atSeconds, Path output) throws IOException, InterruptedException {
        run(List.of(props.ffmpeg(), "-hide_banner", "-nostdin", "-y", "-protocol_whitelist", "file", "-ss", String.format("%.2f", atSeconds),
                "-i", input.toString(), "-frames:v", "1", "-vf", "scale=-2:720", "-q:v", "3", output.toString()), output.getParent());
    }

    private String run(List<String> cmd, Path workDir) throws IOException, InterruptedException {
        Path log = Files.createTempFile(workDir, "proc", ".log");
        Path stdout = Files.createTempFile(workDir, "proc", ".out");
        Process p = new ProcessBuilder(cmd).directory(workDir.toFile()).redirectError(log.toFile()).redirectOutput(stdout.toFile()).start();
        if (!p.waitFor(props.ffmpegTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
            p.destroyForcibly();
            throw new IOException(cmd.getFirst() + " timed out after " + props.ffmpegTimeout());
        }
        String err = Files.readString(log, StandardCharsets.UTF_8);
        if (p.exitValue() != 0) {
            String tail = err.length() > 1500 ? err.substring(err.length() - 1500) : err;
            Ffmpeg.log.debug("{} failed: {}", cmd.getFirst(), tail);
            throw new MediaRejected("decode_failed", "Media could not be decoded: " + tail.lines().reduce((a, b) -> b).orElse("unknown error"));
        }
        return Files.readString(stdout, StandardCharsets.UTF_8);
    }

    /** Non-retryable rejection of the input media itself. */
    public static class MediaRejected extends RuntimeException {
        public final String code;

        public MediaRejected(String code, String message) {
            super(message);
            this.code = code;
        }
    }
}
