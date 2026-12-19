package com.bprr.lms.shared.web;

import java.time.Duration;

public interface RateLimiter {
    /** @return remaining requests in the current window, or a negative number when the limit is exceeded. */
    long consume(String key, int limit, Duration window);
}
