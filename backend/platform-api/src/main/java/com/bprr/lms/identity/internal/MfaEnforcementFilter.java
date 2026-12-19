package com.bprr.lms.identity.internal;

import com.bprr.lms.shared.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Requires a second authentication factor (as asserted by Keycloak) for administrative APIs when enabled. */
class MfaEnforcementFilter extends OncePerRequestFilter {
    private final boolean required;

    MfaEnforcementFilter(boolean required) {
        this.required = required;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (required && request.getRequestURI().startsWith("/api/v1/admin/")) {
            var user = CurrentUser.get();
            if (user.isPresent() && !user.get().mfaAuthenticated()) {
                response.setStatus(403);
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.getWriter().write("{\"type\":\"https://docs.lms.local/errors/mfa_required\",\"title\":\"Forbidden\","
                        + "\"status\":403,\"code\":\"mfa_required\",\"detail\":\"Multi-factor authentication is required for administrative access\"}");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
