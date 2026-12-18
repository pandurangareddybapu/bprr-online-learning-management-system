package com.bprr.lms.media.internal;

import com.bprr.lms.media.MediaKind;
import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media_assets")
class MediaAsset extends BaseEntity {
    enum Status { UPLOADING, PROCESSING, READY, FAILED, DELETED }

    @Column(name = "owner_id")
    private UUID ownerId;
    @Column(name = "course_id")
    private UUID courseId;
    @Enumerated(EnumType.STRING)
    private MediaKind kind;
    @Enumerated(EnumType.STRING)
    private Status status = Status.UPLOADING;
    @Column(name = "original_filename")
    private String originalFilename;
    @Column(name = "content_type")
    private String contentType;
    @Column(name = "detected_type")
    private String detectedType;
    @Column(name = "size_bytes")
    private long sizeBytes;
    @Column(name = "source_key")
    private String sourceKey;
    @Column(name = "hls_master_key")
    private String hlsMasterKey;
    @Column(name = "thumbnail_key")
    private String thumbnailKey;
    @Column(name = "duration_seconds")
    private BigDecimal durationSeconds;
    private Integer width;
    private Integer height;
    @Column(name = "video_codec")
    private String videoCodec;
    @Column(name = "audio_codec")
    private String audioCodec;
    @Column(name = "failure_reason")
    private String failureReason;
    @Column(name = "ready_at")
    private Instant readyAt;
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected MediaAsset() {}

    MediaAsset(UUID ownerId, UUID courseId, MediaKind kind, String filename, String contentType, long sizeBytes) {
        this.ownerId = ownerId;
        this.courseId = courseId;
        this.kind = kind;
        this.originalFilename = filename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sourceKey = "originals/" + ownerId + "/" + getId();
    }

    void processing(String detectedType) {
        this.detectedType = detectedType;
        this.status = Status.PROCESSING;
    }

    void ready(BigDecimal duration, Integer width, Integer height, String videoCodec, String audioCodec, String masterKey, String thumbnailKey) {
        this.status = Status.READY;
        this.durationSeconds = duration == null ? null : duration.setScale(2, RoundingMode.HALF_UP);
        this.width = width;
        this.height = height;
        this.videoCodec = videoCodec;
        this.audioCodec = audioCodec;
        this.hlsMasterKey = masterKey;
        this.thumbnailKey = thumbnailKey;
        this.readyAt = Instant.now();
        this.failureReason = null;
    }

    void fail(String reason) {
        this.status = Status.FAILED;
        this.failureReason = reason;
    }

    void delete() {
        this.status = Status.DELETED;
        this.deletedAt = Instant.now();
    }

    int durationWholeSeconds() {
        return durationSeconds == null ? 0 : durationSeconds.setScale(0, RoundingMode.HALF_UP).intValue();
    }

    String hlsPrefix() { return "hls/" + getId() + "/"; }

    UUID getOwnerId() { return ownerId; }
    UUID getCourseId() { return courseId; }
    MediaKind getKind() { return kind; }
    Status getStatus() { return status; }
    String getOriginalFilename() { return originalFilename; }
    String getContentType() { return contentType; }
    String getDetectedType() { return detectedType; }
    long getSizeBytes() { return sizeBytes; }
    String getSourceKey() { return sourceKey; }
    String getHlsMasterKey() { return hlsMasterKey; }
    String getThumbnailKey() { return thumbnailKey; }
    String getFailureReason() { return failureReason; }
    Integer getWidth() { return width; }
    Integer getHeight() { return height; }
}
