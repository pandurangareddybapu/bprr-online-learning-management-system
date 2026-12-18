package com.bprr.lms.governance.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_logs")
class AuditLog {
    @Id
    private UUID id;
    @Column(name = "actor_id")
    private UUID actorId;
    private String action;
    @Column(name = "resource_type")
    private String resourceType;
    @Column(name = "resource_id")
    private String resourceId;
    private String details;
    @Column(name = "ip_address")
    private String ipAddress;
    @Column(name = "correlation_id")
    private String correlationId;
    @Column(name = "occurred_at")
    private Instant occurredAt;

    protected AuditLog() {}

    AuditLog(UUID id, UUID actorId, String action, String resourceType, String resourceId, String details, String ip,
             String correlationId, Instant occurredAt) {
        this.id = id;
        this.actorId = actorId;
        this.action = action;
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.details = details;
        this.ipAddress = ip;
        this.correlationId = correlationId;
        this.occurredAt = occurredAt;
    }

    public UUID getId() { return id; }
    public UUID getActorId() { return actorId; }
    public String getAction() { return action; }
    public String getResourceType() { return resourceType; }
    public String getResourceId() { return resourceId; }
    public String getDetails() { return details; }
    public String getIpAddress() { return ipAddress; }
    public String getCorrelationId() { return correlationId; }
    public Instant getOccurredAt() { return occurredAt; }
}
