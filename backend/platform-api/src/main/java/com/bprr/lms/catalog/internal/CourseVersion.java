package com.bprr.lms.catalog.internal;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** Immutable snapshot of course metadata + curriculum at each publication, for auditability and rollback analysis. */
@Entity
@Table(name = "course_versions")
class CourseVersion {
    @Id
    private UUID id;
    @Column(name = "course_id")
    private UUID courseId;
    @Column(name = "version_no")
    private int versionNo;
    @JdbcTypeCode(SqlTypes.JSON)
    private String snapshot;
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(name = "published_by")
    private UUID publishedBy;

    protected CourseVersion() {}

    CourseVersion(UUID id, UUID courseId, int versionNo, String snapshot, UUID publishedBy) {
        this.id = id;
        this.courseId = courseId;
        this.versionNo = versionNo;
        this.snapshot = snapshot;
        this.publishedAt = Instant.now();
        this.publishedBy = publishedBy;
    }

    int getVersionNo() { return versionNo; }
    Instant getPublishedAt() { return publishedAt; }
    String getSnapshot() { return snapshot; }
}
