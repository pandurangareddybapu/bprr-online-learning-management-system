package com.bprr.lms.subscription.internal;

import com.bprr.lms.payment.*;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.domain.Money;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.subscription.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@Transactional
class SubscriptionService implements SubscriptionApi {
    private static final List<Subscription.Status> LIVE = List.of(Subscription.Status.PENDING_PAYMENT, Subscription.Status.ACTIVE, Subscription.Status.PAST_DUE);
    private static final long MIN_CHARGE_MINOR = 100;

    private final PlanRepository plans;
    private final EntitlementRuleRepository rules;
    private final SubscriptionRepository subscriptions;
    private final SubscriptionEventRepository history;
    private final PaymentApi payments;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final BigDecimal gstRate;
    private final Duration grace;
    private final Duration reminderBefore;

    SubscriptionService(PlanRepository plans, EntitlementRuleRepository rules, SubscriptionRepository subscriptions, SubscriptionEventRepository history,
                        PaymentApi payments, ApplicationEventPublisher events, Auditor auditor,
                        @Value("${lms.commerce.gst-rate-percent}") BigDecimal gstRate, @Value("${lms.subscription.grace-days}") int graceDays,
                        @Value("${lms.subscription.reminder-days-before}") int reminderDays) {
        this.plans = plans;
        this.rules = rules;
        this.subscriptions = subscriptions;
        this.history = history;
        this.payments = payments;
        this.events = events;
        this.auditor = auditor;
        this.gstRate = gstRate;
        this.grace = Duration.ofDays(graceDays);
        this.reminderBefore = Duration.ofDays(reminderDays);
    }

    record ChargeResult(SubscriptionInfo subscription, CheckoutSession checkout) {}

    // ------------------------------------------------------------------ queries

    SubscriptionInfo info(Subscription s) {
        SubscriptionPlan p = plans.findById(s.getPlanId()).orElseThrow();
        String pending = s.getPendingPlanId() == null ? null : plans.findById(s.getPendingPlanId()).map(SubscriptionPlan::getCode).orElse(null);
        return new SubscriptionInfo(s.getId(), s.getUserId(), p.getCode(), p.getName(), p.getBillingPeriod().name(), p.getPriceMinor(),
                s.getStatus().name(), s.getCurrentPeriodStart(), s.getCurrentPeriodEnd(), s.getGraceUntil(), s.isCancelAtPeriodEnd(), pending);
    }

    private Optional<Subscription> live(UUID userId) {
        return subscriptions.findByUserAndStatuses(userId, LIVE).stream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SubscriptionInfo> current(UUID userId) {
        return live(userId).map(this::info);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasAccess(UUID userId, UUID categoryId) {
        return live(userId).filter(s -> s.inGoodStanding(Instant.now()))
                .map(s -> rules.findByPlanId(s.getPlanId()).stream().anyMatch(r -> r.getCategoryId() == null || r.getCategoryId().equals(categoryId)))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Charge> chargesBetween(Instant from, Instant to) {
        return history.capturedBetween(from, to).stream().map(e -> new Charge(e.getSubscriptionId(), e.getPaymentId(),
                Objects.requireNonNullElse(e.getAmountMinor(), 0L), Objects.requireNonNullElse(e.getTaxMinor(), 0L), e.getOccurredAt())).toList();
    }

    @Transactional(readOnly = true)
    List<SubscriptionPlan> activePlans() {
        return plans.findByActiveTrueOrderByPriceMinorAsc();
    }

    // ------------------------------------------------------------------ commands

    private SubscriptionPlan plan(String code) {
        return plans.findByCode(code).filter(SubscriptionPlan::isActive).orElseThrow(() -> ApiException.notFound("Plan", code));
    }

    private ChargeResult charge(Subscription s, SubscriptionEvent.Type type, SubscriptionPlan plan, long amount, String detail) {
        SubscriptionEvent intent = history.save(new SubscriptionEvent(Ids.newId(), s.getId(), type, plan.getId(), amount,
                Money.inclusiveTax(amount, gstRate), null, detail));
        CheckoutSession checkout = payments.createPayment(PaymentReference.SUBSCRIPTION, intent.getId(), s.getUserId(), amount, plan.getCurrency(),
                "sub-" + s.getId().toString().substring(0, 8));
        intent.attachPayment(checkout.paymentId());
        return new ChargeResult(info(s), checkout);
    }

    ChargeResult subscribe(UUID userId, String planCode) {
        SubscriptionPlan plan = plan(planCode);
        Optional<Subscription> existing = live(userId);
        if (existing.isPresent()) {
            Subscription s = existing.get();
            if (s.getStatus() != Subscription.Status.PENDING_PAYMENT)
                throw ApiException.conflict("already_subscribed", "You already have a subscription; use renew or change-plan");
            s.end(Subscription.Status.CANCELLED); // abandon previous unpaid attempt
            subscriptions.flush();
        }
        Subscription s = subscriptions.save(new Subscription(userId, plan.getId()));
        auditor.record("subscription.started", "subscription", s.getId(), plan.getCode());
        return charge(s, SubscriptionEvent.Type.CHARGE_INITIAL, plan, plan.getPriceMinor(), null);
    }

    ChargeResult renew(UUID userId) {
        Subscription s = live(userId).orElseThrow(() -> ApiException.notFound("Subscription for user", userId));
        if (s.getStatus() == Subscription.Status.PENDING_PAYMENT) throw ApiException.rule("pending_payment", "Complete the pending payment first");
        if (s.getStatus() == Subscription.Status.ACTIVE && s.getCurrentPeriodEnd().minus(Duration.ofDays(15)).isAfter(Instant.now()))
            throw ApiException.rule("too_early", "Renewal opens 15 days before the period ends");
        SubscriptionPlan plan = plans.findById(Objects.requireNonNullElse(s.getPendingPlanId(), s.getPlanId())).orElseThrow();
        return charge(s, SubscriptionEvent.Type.CHARGE_RENEWAL, plan, plan.getPriceMinor(), null);
    }

    /**
     * Upgrades take effect after payment of the prorated difference and start a fresh period on the new plan.
     * Downgrades are scheduled for the next renewal (no refund of the current period).
     */
    ChargeResult changePlan(UUID userId, String planCode) {
        Subscription s = live(userId).filter(x -> x.getStatus() == Subscription.Status.ACTIVE)
                .orElseThrow(() -> ApiException.rule("no_active_subscription", "An active subscription is required"));
        SubscriptionPlan current = plans.findById(s.getPlanId()).orElseThrow();
        SubscriptionPlan target = plan(planCode);
        if (target.getId().equals(current.getId())) throw ApiException.rule("same_plan", "Already on this plan");
        boolean upgrade = target.getTier() > current.getTier() || (target.getTier() == current.getTier() && target.getPriceMinor() > current.getPriceMinor());
        if (!upgrade) {
            s.scheduleDowngrade(target.getId());
            history.save(new SubscriptionEvent(Ids.newId(), s.getId(), SubscriptionEvent.Type.DOWNGRADE_SCHEDULED, target.getId(), null, null, null, null));
            return new ChargeResult(info(s), null);
        }
        Instant now = Instant.now();
        double remaining = Math.max(0, Duration.between(now, s.getCurrentPeriodEnd()).toSeconds())
                / (double) Duration.between(s.getCurrentPeriodStart(), s.getCurrentPeriodEnd()).toSeconds();
        long credit = Math.round(current.getPriceMinor() * remaining);
        long amount = Math.max(MIN_CHARGE_MINOR, target.getPriceMinor() - credit);
        return charge(s, SubscriptionEvent.Type.CHARGE_UPGRADE, target, amount, "credit=" + credit);
    }

    SubscriptionInfo cancel(UUID userId, boolean cancel) {
        Subscription s = live(userId).orElseThrow(() -> ApiException.notFound("Subscription for user", userId));
        if (s.getStatus() == Subscription.Status.PENDING_PAYMENT && cancel) {
            s.end(Subscription.Status.CANCELLED);
        } else {
            s.setCancelAtPeriodEnd(cancel);
        }
        history.save(new SubscriptionEvent(Ids.newId(), s.getId(), cancel ? SubscriptionEvent.Type.CANCEL_SCHEDULED : SubscriptionEvent.Type.CANCEL_REVOKED,
                s.getPlanId(), null, null, null, null));
        auditor.record(cancel ? "subscription.cancel_scheduled" : "subscription.cancel_revoked", "subscription", s.getId(), null);
        return info(s);
    }

    // ------------------------------------------------------------------ payment outcomes (outbox-backed listeners)

    @ApplicationModuleListener
    void on(PaymentCaptured e) {
        if (e.reference() != PaymentReference.SUBSCRIPTION) return;
        if (history.existsByIdempotencyKey("capture:" + e.paymentId())) return;
        SubscriptionEvent intent = history.findById(e.referenceId()).orElseThrow();
        Subscription s = subscriptions.findById(intent.getSubscriptionId()).orElseThrow();
        SubscriptionPlan plan = plans.findById(intent.getPlanId()).orElseThrow();
        history.save(new SubscriptionEvent(Ids.newId(), s.getId(), SubscriptionEvent.Type.PAYMENT_CAPTURED, plan.getId(), e.amountMinor(),
                Money.inclusiveTax(e.amountMinor(), gstRate), "capture:" + e.paymentId(), intent.getEventType().name()))
                .attachPayment(e.paymentId());
        Instant now = Instant.now();
        switch (intent.getEventType()) {
            case CHARGE_INITIAL, CHARGE_UPGRADE -> {
                s.activate(plan.getId(), now, plan.periodEndFrom(now));
                if (s.getStatus() == Subscription.Status.ACTIVE && intent.getEventType() == SubscriptionEvent.Type.CHARGE_UPGRADE) s.setCancelAtPeriodEnd(false);
            }
            case CHARGE_RENEWAL -> {
                Instant start = s.getCurrentPeriodEnd() != null && s.getCurrentPeriodEnd().isAfter(now) ? s.getCurrentPeriodEnd() : now;
                s.renew(plan.getId(), start, plan.periodEndFrom(start));
            }
            default -> throw new IllegalStateException("Unexpected charge type " + intent.getEventType());
        }
        history.save(new SubscriptionEvent(Ids.newId(), s.getId(), intent.getEventType() == SubscriptionEvent.Type.CHARGE_RENEWAL
                ? SubscriptionEvent.Type.RENEWED : intent.getEventType() == SubscriptionEvent.Type.CHARGE_UPGRADE
                ? SubscriptionEvent.Type.UPGRADED : SubscriptionEvent.Type.ACTIVATED, plan.getId(), null, null, null, null));
        auditor.record("subscription.paid", "subscription", s.getId(), intent.getEventType().name());
        events.publishEvent(new SubscriptionActivated(s.getId(), s.getUserId(), plan.getName(), s.getCurrentPeriodEnd()));
    }

    @ApplicationModuleListener
    void on(PaymentFailed e) {
        if (e.reference() != PaymentReference.SUBSCRIPTION) return;
        if (history.existsByIdempotencyKey("failed:" + e.paymentId())) return;
        SubscriptionEvent intent = history.findById(e.referenceId()).orElseThrow();
        history.save(new SubscriptionEvent(Ids.newId(), intent.getSubscriptionId(), SubscriptionEvent.Type.PAYMENT_FAILED, intent.getPlanId(),
                null, null, "failed:" + e.paymentId(), e.reason()));
        subscriptions.findById(intent.getSubscriptionId())
                .ifPresent(s -> events.publishEvent(new SubscriptionPaymentFailed(s.getId(), s.getUserId(), e.reason())));
    }

    // ------------------------------------------------------------------ lifecycle

    @Scheduled(cron = "0 */15 * * * *")
    void lifecycle() {
        Instant now = Instant.now();
        // Renewal reminders
        for (Subscription s : subscriptions.findTop200ByStatusAndCurrentPeriodEndBefore(Subscription.Status.ACTIVE, now.plus(reminderBefore))) {
            if (s.getCurrentPeriodEnd().isAfter(now) && !s.isCancelAtPeriodEnd() && !Objects.equals(s.getRenewalReminderSentFor(), s.getCurrentPeriodEnd())) {
                s.reminderSent();
                events.publishEvent(new SubscriptionRenewalDue(s.getId(), s.getUserId(), plans.findById(s.getPlanId()).map(SubscriptionPlan::getName).orElse(""), s.getCurrentPeriodEnd()));
            }
        }
        // Period ended: cancel or enter grace
        for (Subscription s : subscriptions.findTop200ByStatusAndCurrentPeriodEndBefore(Subscription.Status.ACTIVE, now)) {
            if (s.isCancelAtPeriodEnd()) {
                s.end(Subscription.Status.CANCELLED);
                record(s, SubscriptionEvent.Type.CANCELLED);
                events.publishEvent(new SubscriptionEnded(s.getId(), s.getUserId(), "cancelled"));
            } else {
                s.pastDue(s.getCurrentPeriodEnd().plus(grace));
                record(s, SubscriptionEvent.Type.PAST_DUE);
                events.publishEvent(new SubscriptionPastDue(s.getId(), s.getUserId(), s.getGraceUntil()));
            }
        }
        // Grace expired
        for (Subscription s : subscriptions.findTop200ByStatusAndGraceUntilBefore(Subscription.Status.PAST_DUE, now)) {
            s.end(Subscription.Status.EXPIRED);
            record(s, SubscriptionEvent.Type.EXPIRED);
            events.publishEvent(new SubscriptionEnded(s.getId(), s.getUserId(), "expired"));
        }
        // Abandoned first payments
        for (Subscription s : subscriptions.findTop200ByStatusAndCreatedAtBefore(Subscription.Status.PENDING_PAYMENT, now.minus(Duration.ofDays(1)))) {
            s.end(Subscription.Status.EXPIRED);
            record(s, SubscriptionEvent.Type.EXPIRED);
        }
    }

    private void record(Subscription s, SubscriptionEvent.Type type) {
        history.save(new SubscriptionEvent(Ids.newId(), s.getId(), type, s.getPlanId(), null, null, null, null));
    }

    // ------------------------------------------------------------------ admin

    SubscriptionPlan createPlan(String code, String name, String description, SubscriptionPlan.Period period, long price, int tier, List<UUID> categoryIds) {
        if (plans.findByCode(code).isPresent()) throw ApiException.conflict("plan_exists", "Plan code already exists");
        SubscriptionPlan p = plans.save(new SubscriptionPlan(code, name, description, period, price, tier));
        if (categoryIds == null || categoryIds.isEmpty()) rules.save(new EntitlementRule(Ids.newId(), p.getId(), null));
        else categoryIds.forEach(c -> rules.save(new EntitlementRule(Ids.newId(), p.getId(), c)));
        auditor.record("subscription.plan_created", "subscription_plan", p.getId(), code + " " + price);
        return p;
    }

    SubscriptionPlan updatePlan(UUID id, String name, String description, Long price, Boolean active) {
        SubscriptionPlan p = plans.findById(id).orElseThrow(() -> ApiException.notFound("Plan", id));
        p.update(name, description, price, active);
        auditor.record("subscription.plan_updated", "subscription_plan", id, "price=" + price + " active=" + active);
        return p;
    }
}
