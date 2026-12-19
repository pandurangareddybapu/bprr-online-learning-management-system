package com.bprr.lms.revenue.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "commission_rules")
class CommissionRule extends BaseEntity {
    enum Scope { DEFAULT, INSTRUCTOR, COURSE }

    @Enumerated(EnumType.STRING) Scope scope;
    @Column(name = "instructor_id") UUID instructorId;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "platform_percent") BigDecimal platformPercent;
    @Column(name = "valid_from") Instant validFrom;
    @Column(name = "valid_until") Instant validUntil;
    @Column(name = "created_by") UUID createdBy;

    protected CommissionRule() {}

    CommissionRule(Scope scope, UUID instructorId, UUID courseId, BigDecimal pct, Instant from, Instant until, UUID by) {
        this.scope = scope;
        this.instructorId = instructorId;
        this.courseId = courseId;
        this.platformPercent = pct;
        this.validFrom = from;
        this.validUntil = until;
        this.createdBy = by;
    }

    boolean activeAt(Instant t) { return !validFrom.isAfter(t) && (validUntil == null || validUntil.isAfter(t)); }
}

@Entity
@Table(name = "instructor_ledger_entries")
class LedgerEntry {
    enum Type { SALE_CREDIT, REFUND_DEBIT, SUBSCRIPTION_CREDIT, PAYOUT_DEBIT, PAYOUT_REVERSAL, ADJUSTMENT }

    @Id UUID id;
    @Column(name = "instructor_id") UUID instructorId;
    @Enumerated(EnumType.STRING) @Column(name = "entry_type") Type entryType;
    @Column(name = "amount_minor") long amountMinor;
    @Column(name = "gross_minor") long grossMinor;
    @Column(name = "platform_fee_minor") long platformFeeMinor;
    @Column(name = "tax_minor") long taxMinor;
    String currency;
    String reference;
    @Column(name = "order_id") UUID orderId;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "payout_id") UUID payoutId;
    String description;
    @Column(name = "available_at") Instant availableAt;
    @Column(name = "created_at") Instant createdAt;

    protected LedgerEntry() {}

    LedgerEntry(UUID id, UUID instructorId, Type type, long amount, long gross, long fee, long tax, String currency, String reference,
                UUID orderId, UUID courseId, UUID payoutId, String description, Instant availableAt) {
        this.id = id;
        this.instructorId = instructorId;
        this.entryType = type;
        this.amountMinor = amount;
        this.grossMinor = gross;
        this.platformFeeMinor = fee;
        this.taxMinor = tax;
        this.currency = currency;
        this.reference = reference;
        this.orderId = orderId;
        this.courseId = courseId;
        this.payoutId = payoutId;
        this.description = description;
        this.availableAt = availableAt;
        this.createdAt = Instant.now();
    }
}

@Entity
@Table(name = "instructor_payouts")
class Payout extends BaseEntity {
    enum Status { PENDING, PROCESSING, PAID, FAILED }

    @Column(name = "instructor_id") UUID instructorId;
    @Column(name = "amount_minor") long amountMinor;
    String currency;
    @Enumerated(EnumType.STRING) Status status = Status.PENDING;
    @Column(name = "period_end") Instant periodEnd;
    @Column(name = "run_key") String runKey;
    @Column(name = "provider_ref") String providerRef;
    @Column(name = "failure_reason") String failureReason;
    @Column(name = "paid_at") Instant paidAt;

    protected Payout() {}

    Payout(UUID instructorId, long amount, String currency, Instant periodEnd, String runKey) {
        this.instructorId = instructorId;
        this.amountMinor = amount;
        this.currency = currency;
        this.periodEnd = periodEnd;
        this.runKey = runKey;
    }
}

@Entity
@Table(name = "payout_reconciliations")
class PayoutReconciliation {
    @Id UUID id;
    @Column(name = "payout_id") UUID payoutId;
    @Column(name = "provider_status") String providerStatus;
    @Column(name = "provider_amount_minor") Long providerAmountMinor;
    boolean matched;
    String notes;
    @Column(name = "checked_at") Instant checkedAt;

    protected PayoutReconciliation() {}

    PayoutReconciliation(UUID id, UUID payoutId, String status, Long amount, boolean matched, String notes) {
        this.id = id;
        this.payoutId = payoutId;
        this.providerStatus = status;
        this.providerAmountMinor = amount;
        this.matched = matched;
        this.notes = notes;
        this.checkedAt = Instant.now();
    }
}
