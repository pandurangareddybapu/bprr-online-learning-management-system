package com.bprr.lms.media.internal;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * HMAC-SHA256 signed playback tokens: {@code base64url(assetId:userId:expEpoch).base64url(sig)}.
 * Stateless so edge/CDN token validation can be implemented with the same key if media delivery is moved to the edge.
 */
@Component
class PlaybackTokens {
    record Claims(UUID assetId, UUID userId, Instant expiresAt) {}

    private final byte[] key;

    PlaybackTokens(MediaProperties props) {
        this.key = props.playbackSigningKey().getBytes(StandardCharsets.UTF_8);
    }

    String issue(UUID assetId, UUID userId, Instant expiresAt) {
        String payload = assetId + ":" + userId + ":" + expiresAt.getEpochSecond();
        String p = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return p + "." + sign(p);
    }

    Optional<Claims> verify(String token, Instant now) {
        if (token == null || token.length() > 512) return Optional.empty();
        int dot = token.indexOf('.');
        if (dot <= 0) return Optional.empty();
        String p = token.substring(0, dot);
        String sig = token.substring(dot + 1);
        if (!MessageDigest.isEqual(sign(p).getBytes(StandardCharsets.US_ASCII), sig.getBytes(StandardCharsets.US_ASCII))) return Optional.empty();
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(p), StandardCharsets.UTF_8).split(":");
            Instant exp = Instant.ofEpochSecond(Long.parseLong(parts[2]));
            if (exp.isBefore(now)) return Optional.empty();
            return Optional.of(new Claims(UUID.fromString(parts[0]), UUID.fromString(parts[1]), exp));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
