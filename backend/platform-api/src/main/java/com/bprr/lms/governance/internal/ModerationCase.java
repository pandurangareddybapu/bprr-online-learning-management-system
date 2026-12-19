package com.bprr.lms.governance.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "moderation_cases")
class ModerationCase extends BaseEntity {
    enum Status { OPEN, RESOLVED, DISMISSED }

    @Column(name = "resource_type")
    private String resourceType;
    @Column(name = "resource_id")
    private UUID resourceId;
    private String reason;
    private String details;
    @Enumerated(EnumType.STRING)
    private Status status = Status.OPEN;
    @Column(name = "reported_by")
    private UUID reportedBy;
    private String resolution;
    @Column(name = "resolved_by")
    private UUID resolvedBy;
    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected ModerationCase() {}

    ModerationCase(String resourceType, UUID resourceId, String reason, String details, UUID reportedBy) {
        this.resourceType = resourceType;
        this.resourceId = resourceId;
        this.reason = reason;
        this.details = details;
        this.reportedBy = reportedBy;
    }

    void close(Status status, String resolution, UUID by) {
        this.status = status;
        this.resolution = resolution;
        this.resolvedBy = by;
        this.resolvedAt = Instant.now();
    }

    public String getResourceType() { return resourceType; }
    public UUID getResourceId() { return resourceId; }
    public String getReason() { return reason; }
    public String getDetails() { return details; }
    public Status getStatus() { return status; }
    public UUID getReportedBy() { return reportedBy; }
    public String getResolution() { return resolution; }
    public UUID getResolvedBy() { return resolvedBy; }
    public Instant getResolvedAt() { return resolvedAt; }
}
