package com.bprr.lms.payment.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_events")
class WebhookEventRecord {
    @Id
    private UUID id;
    private String provider;
    @Column(name = "event_id")
    private String eventId;
    @Column(name = "event_type")
    private String eventType;
    private String payload;
    private String status;
    private String error;
    @Column(name = "received_at")
    private Instant receivedAt;
    @Column(name = "processed_at")
    private Instant processedAt;

    protected WebhookEventRecord() {}

    WebhookEventRecord(UUID id, String provider, String eventId, String eventType, String payload) {
        this.id = id;
        this.provider = provider;
        this.eventId = eventId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = "RECEIVED";
        this.receivedAt = Instant.now();
    }

    void processed() { status = "PROCESSED"; processedAt = Instant.now(); }
    void ignored(String why) { status = "IGNORED"; error = why; processedAt = Instant.now(); }
}
