package com.bprr.lms.shared.audit;

import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.CurrentUser;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Records an audit trail entry in the caller's transaction (the governance listener is synchronous). */
@Component
public class Auditor {
    private final ApplicationEventPublisher events;

    public Auditor(ApplicationEventPublisher events) {
        this.events = events;
    }

    public void record(String action, String resourceType, Object resourceId, String details) {
        UUID actor = CurrentUser.get().map(AuthenticatedUser::id).orElse(null);
        events.publishEvent(new AuditEvent(actor, action, resourceType, resourceId == null ? null : resourceId.toString(),
                details, MDC.get("correlationId"), Instant.now()));
    }
}
