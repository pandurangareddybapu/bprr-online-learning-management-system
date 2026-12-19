package com.bprr.lms.media.internal;

import com.bprr.lms.media.internal.storage.ObjectStorage;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Token-gated HLS delivery. Playlists are rewritten so every segment/sub-playlist URI carries the playback token.
 * In production place a CDN/edge cache in front; segments are immutable and cacheable per token.
 */
@RestController
@Tag(name = "Media delivery")
class MediaDeliveryController {
    private static final Pattern SAFE_PATH = Pattern.compile("^[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.(m3u8|ts|m4s|mp4|aac|vtt)$");
    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");

    private final MediaService media;
    private final ObjectStorage storage;

    MediaDeliveryController(MediaService media, ObjectStorage storage) {
        this.media = media;
        this.storage = storage;
    }

    @GetMapping("/media/hls/{assetId}/captions/{language}.vtt")
    void caption(@PathVariable UUID assetId, @PathVariable String language, @RequestParam String token, HttpServletResponse resp) throws IOException {
        if (media.verifyToken(assetId, token).isEmpty()) {
            resp.sendError(HttpStatus.FORBIDDEN.value());
            return;
        }
        var key = media.captionKey(assetId, language);
        if (key.isEmpty()) {
            resp.sendError(404);
            return;
        }
        stream(key.get(), "text/vtt; charset=utf-8", CacheControl.maxAge(Duration.ofHours(1)).cachePrivate(), resp);
    }

    @GetMapping("/media/hls/{assetId}/{*path}")
    void hls(@PathVariable UUID assetId, @PathVariable String path, @RequestParam(required = false) String token,
             HttpServletResponse resp) throws IOException {
        String rel = path.startsWith("/") ? path.substring(1) : path;
        if (!SAFE_PATH.matcher(rel).matches()) {
            resp.sendError(400);
            return;
        }
        if (media.verifyToken(assetId, token).isEmpty()) {
            resp.sendError(HttpStatus.FORBIDDEN.value());
            return;
        }
        var key = media.hlsKey(assetId, rel);
        if (key.isEmpty()) {
            resp.sendError(404);
            return;
        }
        if (rel.endsWith(".m3u8")) {
            var obj = storage.get(key.get());
            if (obj.isEmpty()) {
                resp.sendError(404);
                return;
            }
            String playlist;
            try (InputStream in = obj.get().content()) {
                playlist = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            byte[] body = rewritePlaylist(playlist, token).getBytes(StandardCharsets.UTF_8);
            resp.setContentType("application/vnd.apple.mpegurl");
            resp.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
            resp.setContentLength(body.length);
            resp.getOutputStream().write(body);
            return;
        }
        String type = rel.endsWith(".ts") ? "video/mp2t" : rel.endsWith(".vtt") ? "text/vtt" : rel.endsWith(".aac") ? "audio/aac" : "video/mp4";
        stream(key.get(), type, CacheControl.maxAge(Duration.ofHours(6)).cachePrivate().immutable(), resp);
    }

    @GetMapping("/media/public/{assetId}")
    ResponseEntity<Void> publicImage(@PathVariable UUID assetId) {
        return media.publicImageKey(assetId)
                .<ResponseEntity<Void>>map(key -> ResponseEntity.status(HttpStatus.FOUND)
                        .header(HttpHeaders.LOCATION, storage.presignGet(key, Duration.ofMinutes(10), null))
                        .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).build())
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    static String rewritePlaylist(String playlist, String token) {
        String q = "token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
        StringBuilder out = new StringBuilder(playlist.length() + 256);
        for (String line : playlist.split("\r?\n")) {
            String t = line.trim();
            if (t.isEmpty()) {
                out.append('\n');
            } else if (t.startsWith("#")) {
                Matcher m = URI_ATTR.matcher(t);
                out.append(m.replaceAll(r -> Matcher.quoteReplacement("URI=\"" + withQuery(r.group(1), q) + "\""))).append('\n');
            } else {
                out.append(withQuery(t, q)).append('\n');
            }
        }
        return out.toString();
    }

    private static String withQuery(String uri, String q) {
        if (uri.contains("://") || uri.startsWith("/")) return uri; // only relative URIs are ours
        return uri + (uri.contains("?") ? "&" : "?") + q;
    }

    private void stream(String key, String contentType, CacheControl cache, HttpServletResponse resp) throws IOException {
        var obj = storage.get(key);
        if (obj.isEmpty()) {
            resp.sendError(404);
            return;
        }
        resp.setContentType(contentType);
        resp.setHeader(HttpHeaders.CACHE_CONTROL, cache.getHeaderValue());
        if (obj.get().length() >= 0) resp.setContentLengthLong(obj.get().length());
        try (InputStream in = obj.get().content()) {
            in.transferTo(resp.getOutputStream());
        }
    }
}
