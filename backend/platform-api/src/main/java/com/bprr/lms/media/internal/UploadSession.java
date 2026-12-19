package com.bprr.lms.media.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "upload_sessions")
class UploadSession extends BaseEntity {
    enum Status { ACTIVE, COMPLETED, ABORTED, EXPIRED }

    @Column(name = "asset_id")
    private UUID assetId;
    @Column(name = "owner_id")
    private UUID ownerId;
    @Column(name = "storage_upload_id")
    private String storageUploadId;
    @Column(name = "part_size")
    private long partSize;
    @Column(name = "total_parts")
    private int totalParts;
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;
    @Column(name = "expires_at")
    private Instant expiresAt;
    @Column(name = "completed_at")
    private Instant completedAt;

    protected UploadSession() {}

    UploadSession(UUID assetId, UUID ownerId, String storageUploadId, long partSize, int totalParts, Instant expiresAt) {
        this.assetId = assetId;
        this.ownerId = ownerId;
        this.storageUploadId = storageUploadId;
        this.partSize = partSize;
        this.totalParts = totalParts;
        this.expiresAt = expiresAt;
    }

    boolean isActive(Instant now) { return status == Status.ACTIVE && expiresAt.isAfter(now); }
    void complete() { status = Status.COMPLETED; completedAt = Instant.now(); }
    void abort() { status = Status.ABORTED; }
    void expire() { status = Status.EXPIRED; }

    UUID getAssetId() { return assetId; }
    UUID getOwnerId() { return ownerId; }
    String getStorageUploadId() { return storageUploadId; }
    long getPartSize() { return partSize; }
    int getTotalParts() { return totalParts; }
    Status getStatus() { return status; }
    Instant getExpiresAt() { return expiresAt; }
}
