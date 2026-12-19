package com.bprr.lms.media.internal;

import com.bprr.lms.media.contracts.FileSignatures;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PlaybackSecurityTest {
    final MediaProperties props = new MediaProperties("none", 1, 1, 1, 16 * 1024 * 1024, Duration.ofHours(1), Duration.ofMinutes(5),
            Duration.ofHours(2), "test-signing-key-that-is-long-enough-0123456789", 3);
    final PlaybackTokens tokens = new PlaybackTokens(props);

    @Test
    void tokenRoundTripsAndIsBoundToAssetAndExpiry() {
        UUID asset = UUID.randomUUID(), user = UUID.randomUUID();
        String t = tokens.issue(asset, user, Instant.now().plusSeconds(60));
        var claims = tokens.verify(t, Instant.now()).orElseThrow();
        assertThat(claims.assetId()).isEqualTo(asset);
        assertThat(claims.userId()).isEqualTo(user);
        assertThat(tokens.verify(t, Instant.now().plusSeconds(120))).isEmpty();
    }

    @Test
    void tamperedTokenIsRejected() {
        String t = tokens.issue(UUID.randomUUID(), UUID.randomUUID(), Instant.now().plusSeconds(60));
        String forged = tokens.issue(UUID.randomUUID(), UUID.randomUUID(), Instant.now().plusSeconds(60)).split("\\.")[0] + "." + t.split("\\.")[1];
        assertThat(tokens.verify(forged, Instant.now())).isEmpty();
        assertThat(tokens.verify("garbage", Instant.now())).isEmpty();
    }

    @Test
    void playlistUrisGetTokenButAbsoluteUrisDoNot() {
        String in = """
                #EXTM3U
                #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
                360p/index.m3u8
                #EXT-X-MAP:URI="init.mp4"
                https://evil.example/seg.ts
                """;
        String out = MediaDeliveryController.rewritePlaylist(in, "abc.def");
        assertThat(out).contains("360p/index.m3u8?token=abc.def").contains("URI=\"init.mp4?token=abc.def\"")
                .contains("https://evil.example/seg.ts\n");
    }

    @Test
    void fileSignaturesDetectContainerTypes() {
        byte[] mp4 = new byte[]{0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        assertThat(FileSignatures.detect(mp4)).contains("video/mp4");
        assertThat(FileSignatures.compatible("video/quicktime", "video/mp4")).isTrue();
        assertThat(FileSignatures.compatible("image/png", "video/mp4")).isFalse();
        assertThat(FileSignatures.detect("<?php echo 1;".getBytes())).isEmpty();
        assertThat(FileSignatures.detect("WEBVTT\n\n".getBytes())).contains("text/vtt");
    }

    @Test
    void filenamesAreSanitized() {
        assertThat(MediaService.sanitizeFilename("../../etc/passwd")).isEqualTo("passwd");
        assertThat(MediaService.sanitizeFilename("C:\\videos\\intro <1>.mp4")).isEqualTo("intro _1_.mp4");
    }
}
