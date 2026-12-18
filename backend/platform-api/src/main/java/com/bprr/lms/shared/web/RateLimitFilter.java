package com.bprr.lms.shared.web;

import com.bprr.lms.shared.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Runs after the Spring Security chain so authenticated callers are limited by user id. */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private final RateLimiter limiter;
    private final RateLimitProperties props;

    public RateLimitFilter(RateLimiter limiter, RateLimitProperties props) {
        this.limiter = limiter;
        this.props = props;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String p = request.getRequestURI();
        return !props.enabled() || p.startsWith("/actuator") || p.startsWith("/media/hls");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean sensitive = path.startsWith("/api/v1/checkout") || path.contains("/refund") || path.startsWith("/api/v1/reports");
        var user = CurrentUser.get();
        String principal = user.map(u -> "u:" + u.id()).orElseGet(() -> "ip:" + ClientIp.of(request));
        int limit = sensitive ? props.sensitiveLimit() : user.isPresent() ? props.authenticatedLimit() : props.anonymousLimit();
        String key = (sensitive ? "s:" : "g:") + principal;
        long remaining = limiter.consume(key, limit, props.window());
        response.setHeader("RateLimit-Limit", String.valueOf(limit));
        response.setHeader("RateLimit-Remaining", String.valueOf(Math.max(0, remaining)));
        if (remaining < 0) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", String.valueOf(props.window().toSeconds()));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write("{\"type\":\"https://docs.lms.local/errors/rate_limited\",\"title\":\"Too Many Requests\","
                    + "\"status\":429,\"code\":\"rate_limited\",\"detail\":\"Too many requests, retry later\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
