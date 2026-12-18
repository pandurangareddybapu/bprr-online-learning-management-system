package com.bprr.lms.learning.internal;

import com.bprr.lms.learning.EnrollmentSource;
import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Authoritative access grant. Access decisions are always made against PostgreSQL, never analytics stores. */
@Entity
@Table(name = "entitlements")
class Entitlement extends BaseEntity {
    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "course_id")
    private UUID courseId;
    @Enumerated(EnumType.STRING)
    private EnrollmentSource source;
    @Column(name = "source_ref")
    private String sourceRef;
    @Column(name = "valid_from")
    private Instant validFrom;
    @Column(name = "valid_until")
    private Instant validUntil;
    @Column(name = "revoked_at")
    private Instant revokedAt;
    @Column(name = "revoke_reason")
    private String revokeReason;

    protected Entitlement() {}

    Entitlement(UUID userId, UUID courseId, EnrollmentSource source, String sourceRef) {
        this.userId = userId;
        this.courseId = courseId;
        this.source = source;
        this.sourceRef = sourceRef;
        this.validFrom = Instant.now();
    }

    boolean activeAt(Instant now) {
        return revokedAt == null && !validFrom.isAfter(now) && (validUntil == null || validUntil.isAfter(now));
    }

    void revoke(String reason) {
        if (revokedAt == null) {
            revokedAt = Instant.now();
            revokeReason = reason;
        }
    }

    void reinstate() {
        revokedAt = null;
        revokeReason = null;
    }

    UUID getCourseId() { return courseId; }
    String getSourceRef() { return sourceRef; }
}
