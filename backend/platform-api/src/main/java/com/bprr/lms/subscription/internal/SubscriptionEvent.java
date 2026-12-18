package com.bprr.lms.subscription.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Append-only subscription history; charge intents are referenced by payments (reference_id = event id). */
@Entity
@Table(name = "subscription_events")
class SubscriptionEvent {
    enum Type { CHARGE_INITIAL, CHARGE_RENEWAL, CHARGE_UPGRADE, PAYMENT_CAPTURED, PAYMENT_FAILED, ACTIVATED, RENEWED, UPGRADED,
        DOWNGRADE_SCHEDULED, CANCEL_SCHEDULED, CANCEL_REVOKED, PAST_DUE, EXPIRED, CANCELLED }

    @Id
    private UUID id;
    @Column(name = "subscription_id")
    private UUID subscriptionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type")
    private Type eventType;
    @Column(name = "plan_id")
    private UUID planId;
    @Column(name = "payment_id")
    private UUID paymentId;
    @Column(name = "amount_minor")
    private Long amountMinor;
    @Column(name = "tax_minor")
    private Long taxMinor;
    @Column(name = "idempotency_key")
    private String idempotencyKey;
    private String details;
    @Column(name = "occurred_at")
    private Instant occurredAt;

    protected SubscriptionEvent() {}

    SubscriptionEvent(UUID id, UUID subscriptionId, Type type, UUID planId, Long amountMinor, Long taxMinor, String idempotencyKey, String details) {
        this.id = id;
        this.subscriptionId = subscriptionId;
        this.eventType = type;
        this.planId = planId;
        this.amountMinor = amountMinor;
        this.taxMinor = taxMinor;
        this.idempotencyKey = idempotencyKey;
        this.details = details;
        this.occurredAt = Instant.now();
    }

    void attachPayment(UUID paymentId) { this.paymentId = paymentId; }

    UUID getId() { return id; }
    UUID getSubscriptionId() { return subscriptionId; }
    Type getEventType() { return eventType; }
    UUID getPlanId() { return planId; }
    UUID getPaymentId() { return paymentId; }
    Long getAmountMinor() { return amountMinor; }
    Long getTaxMinor() { return taxMinor; }
    Instant getOccurredAt() { return occurredAt; }
}
