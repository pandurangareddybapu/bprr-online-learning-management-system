package com.bprr.lms.shared.web;

import jakarta.servlet.http.HttpServletRequest;

public final class ClientIp {
    private ClientIp() {}

    /** Relies on server.forward-headers-strategy so the trusted proxy's X-Forwarded-For is already applied. */
    public static String of(HttpServletRequest request) {
        return request == null ? null : request.getRemoteAddr();
    }
}
