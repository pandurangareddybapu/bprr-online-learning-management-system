package com.bprr.lms.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

@Configuration(proxyBeanMethods = false)
class RateLimiters {
    private static final Logger log = LoggerFactory.getLogger(RateLimiters.class);

    @Bean
    RateLimiter rateLimiter(RateLimitProperties props, ObjectProvider<StringRedisTemplate> redis) {
        if ("redis".equalsIgnoreCase(props.backend())) {
            StringRedisTemplate template = redis.getObject();
            return (key, limit, window) -> {
                try {
                    long bucket = System.currentTimeMillis() / window.toMillis();
                    String k = "rl:" + key + ":" + bucket;
                    Long count = template.opsForValue().increment(k);
                    if (count != null && count == 1) template.expire(k, window.plusSeconds(1));
                    return limit - (count == null ? 0 : count);
                } catch (RuntimeException e) {
                    // Fail open: availability over strictness; edge limits still apply.
                    log.warn("Rate limiter backend unavailable: {}", e.getMessage());
                    return limit;
                }
            };
        }
        return new InMemoryRateLimiter();
    }

    /** Single-instance limiter for local development and tests. */
    static final class InMemoryRateLimiter implements RateLimiter {
        private final ConcurrentHashMap<String, long[]> windows = new ConcurrentHashMap<>();

        @Override
        public long consume(String key, int limit, Duration window) {
            long bucket = System.currentTimeMillis() / window.toMillis();
            long[] state = windows.compute(key, (k, v) -> {
                if (v == null || v[0] != bucket) return new long[]{bucket, 1};
                v[1]++;
                return v;
            });
            if (windows.size() > 100_000) windows.clear();
            return limit - state[1];
        }
    }
}
