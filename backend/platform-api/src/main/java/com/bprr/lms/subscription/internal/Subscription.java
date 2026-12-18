package com.bprr.lms.subscription.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "subscriptions")
class Subscription extends BaseEntity {
    enum Status { PENDING_PAYMENT, ACTIVE, PAST_DUE, CANCELLED, EXPIRED }

    @Column(name = "user_id")
    private UUID userId;
    @Column(name = "plan_id")
    private UUID planId;
    @Column(name = "pending_plan_id")
    private UUID pendingPlanId;
    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING_PAYMENT;
    @Column(name = "current_period_start")
    private Instant currentPeriodStart;
    @Column(name = "current_period_end")
    private Instant currentPeriodEnd;
    @Column(name = "grace_until")
    private Instant graceUntil;
    @Column(name = "cancel_at_period_end")
    private boolean cancelAtPeriodEnd;
    @Column(name = "cancelled_at")
    private Instant cancelledAt;
    @Column(name = "renewal_reminder_sent_for")
    private Instant renewalReminderSentFor;

    protected Subscription() {}

    Subscription(UUID userId, UUID planId) {
        this.userId = userId;
        this.planId = planId;
    }

    boolean live() { return status == Status.PENDING_PAYMENT || status == Status.ACTIVE || status == Status.PAST_DUE; }

    boolean inGoodStanding(Instant now) {
        return (status == Status.ACTIVE && currentPeriodEnd != null && currentPeriodEnd.isAfter(now))
                || (status == Status.PAST_DUE && graceUntil != null && graceUntil.isAfter(now));
    }

    /** Starts (or restarts after an upgrade) a paid period at {@code start}. */
    void activate(UUID planId, Instant start, Instant end) {
        this.planId = planId;
        this.status = Status.ACTIVE;
        this.currentPeriodStart = start;
        this.currentPeriodEnd = end;
        this.graceUntil = null;
        this.pendingPlanId = null;
    }

    /** Extends by one period from the later of now and the current period end (no lost days for early renewal). */
    void renew(UUID planId, Instant newStart, Instant newEnd) {
        activate(planId, newStart, newEnd);
        this.cancelAtPeriodEnd = false;
    }

    void pastDue(Instant graceUntil) {
        this.status = Status.PAST_DUE;
        this.graceUntil = graceUntil;
    }

    void end(Status terminal) {
        this.status = terminal;
        this.cancelledAt = Instant.now();
    }

    void setCancelAtPeriodEnd(boolean v) { this.cancelAtPeriodEnd = v; }
    void scheduleDowngrade(UUID planId) { this.pendingPlanId = planId; }
    void reminderSent() { this.renewalReminderSentFor = currentPeriodEnd; }

    UUID getUserId() { return userId; }
    UUID getPlanId() { return planId; }
    UUID getPendingPlanId() { return pendingPlanId; }
    Status getStatus() { return status; }
    Instant getCurrentPeriodStart() { return currentPeriodStart; }
    Instant getCurrentPeriodEnd() { return currentPeriodEnd; }
    Instant getGraceUntil() { return graceUntil; }
    boolean isCancelAtPeriodEnd() { return cancelAtPeriodEnd; }
    Instant getRenewalReminderSentFor() { return renewalReminderSentFor; }
}
