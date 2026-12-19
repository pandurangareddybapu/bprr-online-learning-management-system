package com.bprr.lms.media.internal;

import com.bprr.lms.media.contracts.MediaJobType;
import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "video_processing_jobs")
class ProcessingJob extends BaseEntity {
    enum Status { QUEUED, DISPATCHED, RETRY_SCHEDULED, SUCCEEDED, FAILED }

    @Column(name = "asset_id")
    private UUID assetId;
    @Enumerated(EnumType.STRING)
    @Column(name = "job_type")
    private MediaJobType jobType;
    @Enumerated(EnumType.STRING)
    private Status status = Status.QUEUED;
    private int attempts = 1;
    @Column(name = "max_attempts")
    private int maxAttempts;
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;
    @Column(name = "dispatched_at")
    private Instant dispatchedAt;
    @Column(name = "started_at")
    private Instant startedAt;
    @Column(name = "finished_at")
    private Instant finishedAt;
    @Column(name = "last_error_code")
    private String lastErrorCode;
    @Column(name = "last_error")
    private String lastError;

    protected ProcessingJob() {}

    ProcessingJob(UUID assetId, MediaJobType jobType, int maxAttempts) {
        this.assetId = assetId;
        this.jobType = jobType;
        this.maxAttempts = maxAttempts;
        this.startedAt = Instant.now();
    }

    boolean isFinal() { return status == Status.SUCCEEDED || status == Status.FAILED; }

    void dispatched() {
        if (status == Status.QUEUED) {
            status = Status.DISPATCHED;
            dispatchedAt = Instant.now();
        }
    }

    void succeeded() {
        status = Status.SUCCEEDED;
        finishedAt = Instant.now();
        nextAttemptAt = null;
    }

    /** @return true when another attempt was scheduled, false when the job is now terminally failed. */
    boolean failed(boolean retryable, String code, String message) {
        lastErrorCode = code;
        lastError = message;
        if (retryable && attempts < maxAttempts) {
            status = Status.RETRY_SCHEDULED;
            nextAttemptAt = Instant.now().plus(Duration.ofMinutes((long) Math.pow(2, attempts))); // exponential backoff
            return true;
        }
        status = Status.FAILED;
        finishedAt = Instant.now();
        return false;
    }

    void requeue() {
        attempts++;
        status = Status.QUEUED;
        nextAttemptAt = null;
        dispatchedAt = null;
    }

    UUID getAssetId() { return assetId; }
    MediaJobType getJobType() { return jobType; }
    Status getStatus() { return status; }
    int getAttempts() { return attempts; }
    int getMaxAttempts() { return maxAttempts; }
    String getLastError() { return lastError; }
    String getLastErrorCode() { return lastErrorCode; }
    Instant getDispatchedAt() { return dispatchedAt; }
}
