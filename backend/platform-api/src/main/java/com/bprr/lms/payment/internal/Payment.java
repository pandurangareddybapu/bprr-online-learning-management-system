package com.bprr.lms.payment.internal;

import com.bprr.lms.payment.PaymentReference;
import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
class Payment extends BaseEntity {
    enum Status { CREATED, CAPTURED, FAILED, REFUNDED, PARTIALLY_REFUNDED }

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type")
    private PaymentReference referenceType;
    @Column(name = "reference_id")
    private UUID referenceId;
    @Column(name = "user_id")
    private UUID userId;
    private String provider;
    @Column(name = "provider_order_id")
    private String providerOrderId;
    @Column(name = "provider_payment_id")
    private String providerPaymentId;
    @Column(name = "amount_minor")
    private long amountMinor;
    @Column(name = "refunded_minor")
    private long refundedMinor;
    private String currency;
    @Enumerated(EnumType.STRING)
    private Status status = Status.CREATED;
    private String method;
    @Column(name = "failure_reason")
    private String failureReason;
    @Column(name = "captured_at")
    private Instant capturedAt;

    protected Payment() {}

    Payment(PaymentReference type, UUID referenceId, UUID userId, String provider, String providerOrderId, long amountMinor, String currency) {
        this.referenceType = type;
        this.referenceId = referenceId;
        this.userId = userId;
        this.provider = provider;
        this.providerOrderId = providerOrderId;
        this.amountMinor = amountMinor;
        this.currency = currency;
    }

    /** @return true if this call transitioned the payment to CAPTURED (false when already captured: idempotent). */
    boolean capture(String providerPaymentId, String method) {
        if (status == Status.CAPTURED || status == Status.REFUNDED || status == Status.PARTIALLY_REFUNDED) return false;
        this.status = Status.CAPTURED;
        this.providerPaymentId = providerPaymentId;
        this.method = method;
        this.capturedAt = Instant.now();
        this.failureReason = null;
        return true;
    }

    boolean fail(String providerPaymentId, String reason) {
        if (status != Status.CREATED) return false;
        this.status = Status.FAILED;
        if (providerPaymentId != null) this.providerPaymentId = providerPaymentId;
        this.failureReason = reason;
        return true;
    }

    void refunded(long amount) {
        refundedMinor += amount;
        status = refundedMinor >= amountMinor ? Status.REFUNDED : Status.PARTIALLY_REFUNDED;
    }

    PaymentReference getReferenceType() { return referenceType; }
    UUID getReferenceId() { return referenceId; }
    UUID getUserId() { return userId; }
    String getProvider() { return provider; }
    String getProviderOrderId() { return providerOrderId; }
    String getProviderPaymentId() { return providerPaymentId; }
    long getAmountMinor() { return amountMinor; }
    long getRefundedMinor() { return refundedMinor; }
    String getCurrency() { return currency; }
    Status getStatus() { return status; }
    Instant getCapturedAt() { return capturedAt; }
}
