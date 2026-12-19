package com.bprr.lms.shared.audit;

import java.time.Instant;
import java.util.UUID;

/** Published synchronously by modules for security- or finance-relevant actions; persisted by the governance module. */
public record AuditEvent(UUID actorId, String action, String resourceType, String resourceId, String details,
                         String correlationId, Instant occurredAt) {}
