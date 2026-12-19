package com.bprr.lms.shared.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Fixed-window rate limits. Authenticated callers are limited per user, anonymous callers per IP.
 * Edge (NGINX/ingress/CDN) limits should be configured in addition to these application limits.
 */
@ConfigurationProperties("lms.rate-limit")
public record RateLimitProperties(boolean enabled, String backend, Duration window, int anonymousLimit,
                                  int authenticatedLimit, int sensitiveLimit) {
    public RateLimitProperties {
        if (backend == null) backend = "memory";
        if (window == null) window = Duration.ofMinutes(1);
        if (anonymousLimit <= 0) anonymousLimit = 120;
        if (authenticatedLimit <= 0) authenticatedLimit = 600;
        if (sensitiveLimit <= 0) sensitiveLimit = 20;
    }
}
