package com.bprr.lms.revenue.internal;

import com.bprr.lms.commerce.OrderPaid;
import com.bprr.lms.commerce.OrderRefunded;
import com.bprr.lms.instructor.InstructorApi;
import com.bprr.lms.instructor.PayoutAccountRegistrar;
import com.bprr.lms.learning.LearningApi;
import com.bprr.lms.revenue.PayoutStatusChanged;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.domain.Money;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.subscription.SubscriptionApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/**
 * Double-entry-style instructor ledger. Every entry is idempotent on (entry_type, reference), so replayed events
 * (outbox redelivery, duplicate webhooks) never double-credit or double-debit.
 */
@Service
@Transactional
class RevenueService implements PayoutAccountRegistrar {
    private static final Logger log = LoggerFactory.getLogger(RevenueService.class);

    private final CommissionRuleRepository rules;
    private final LedgerRepository ledger;
    private final PayoutRepository payouts;
    private final PayoutReconciliationRepository reconciliations;
    private final PayoutGateway gateway;
    private final InstructorApi instructors;
    private final SubscriptionApi subscriptions;
    private final LearningApi learning;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final Duration hold;
    private final long minPayout;
    private final BigDecimal subscriptionPlatformPercent;
    private final String currency;

    RevenueService(CommissionRuleRepository rules, LedgerRepository ledger, PayoutRepository payouts, PayoutReconciliationRepository reconciliations,
                   PayoutGateway gateway, InstructorApi instructors, SubscriptionApi subscriptions, LearningApi learning, ApplicationEventPublisher events,
                   Auditor auditor, @Value("${lms.revenue.hold-days}") int holdDays, @Value("${lms.revenue.min-payout-minor}") long minPayout,
                   @Value("${lms.revenue.subscription-platform-percent}") BigDecimal subscriptionPlatformPercent,
                   @Value("${lms.payments.currency}") String currency) {
        this.rules = rules;
        this.ledger = ledger;
        this.payouts = payouts;
        this.reconciliations = reconciliations;
        this.gateway = gateway;
        this.instructors = instructors;
        this.subscriptions = subscriptions;
        this.learning = learning;
        this.events = events;
        this.auditor = auditor;
        this.hold = Duration.ofDays(holdDays);
        this.minPayout = minPayout;
        this.subscriptionPlatformPercent = subscriptionPlatformPercent;
        this.currency = currency;
    }

    // ------------------------------------------------------------------ commissions

    /** Most specific active rule wins: course > instructor > default. */
    BigDecimal platformPercent(UUID courseId, UUID instructorId, Instant at) {
        return rules.findByScopeAndCourseId(CommissionRule.Scope.COURSE, courseId).stream().filter(r -> r.activeAt(at)).findFirst()
                .or(() -> rules.findByScopeAndInstructorId(CommissionRule.Scope.INSTRUCTOR, instructorId).stream().filter(r -> r.activeAt(at)).findFirst())
                .or(() -> rules.findByScope(CommissionRule.Scope.DEFAULT).stream().filter(r -> r.activeAt(at))
                        .max(Comparator.comparing(r -> r.validFrom)))
                .map(r -> r.platformPercent).orElseThrow(() -> new IllegalStateException("No default commission rule configured"));
    }

    @ApplicationModuleListener
    void on(OrderPaid e) {
        for (OrderPaid.Line l : e.lines()) {
            if (l.finalPriceMinor() == 0 || ledger.existsByEntryTypeAndReference(LedgerEntry.Type.SALE_CREDIT, l.orderItemId().toString())) continue;
            long net = l.finalPriceMinor() - l.taxMinor();
            BigDecimal pct = platformPercent(l.courseId(), l.instructorId(), e.paidAt());
            long fee = Money.percentOf(net, pct);
            ledger.save(new LedgerEntry(Ids.newId(), l.instructorId(), LedgerEntry.Type.SALE_CREDIT, net - fee, l.finalPriceMinor(), fee, l.taxMinor(),
                    e.currency(), l.orderItemId().toString(), e.orderId(), l.courseId(), null, "Sale " + e.orderNumber() + ": " + l.title(),
                    e.paidAt().plus(hold)));
        }
    }

    @ApplicationModuleListener
    void on(OrderRefunded e) {
        for (OrderRefunded.Line l : e.lines()) {
            String ref = l.orderItemId().toString();
            if (ledger.existsByEntryTypeAndReference(LedgerEntry.Type.REFUND_DEBIT, ref)) continue;
            ledger.findByEntryTypeAndReference(LedgerEntry.Type.SALE_CREDIT, ref).ifPresent(credit ->
                    ledger.save(new LedgerEntry(Ids.newId(), credit.instructorId, LedgerEntry.Type.REFUND_DEBIT, -credit.amountMinor, -credit.grossMinor,
                            -credit.platformFeeMinor, -credit.taxMinor, credit.currency, ref, e.orderId(), l.courseId(), null, "Refund of " + credit.description,
                            // Net against the same bucket: a refund inside the hold window cancels pending earnings, not available ones.
                            credit.availableAt.isAfter(Instant.now()) ? credit.availableAt : Instant.now())));
        }
    }

    /**
     * Allocates the instructor share of a month's net subscription revenue in proportion to subscription-sourced watch time.
     * Idempotent per (month, instructor).
     */
    int allocateSubscriptionRevenue(YearMonth month) {
        Instant from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        long netRevenue = subscriptions.chargesBetween(from, to).stream().mapToLong(c -> c.amountMinor() - c.taxMinor()).sum();
        long pool = netRevenue - Money.percentOf(netRevenue, subscriptionPlatformPercent);
        Map<UUID, Long> seconds = learning.subscriptionWatchSecondsByInstructor(from, to);
        if (pool <= 0 || seconds.isEmpty()) return 0;
        List<UUID> ids = seconds.keySet().stream().sorted().toList();
        long[] shares = Money.allocate(pool, ids.stream().mapToLong(seconds::get).toArray());
        int created = 0;
        for (int i = 0; i < ids.size(); i++) {
            String ref = "sub:" + month + ":" + ids.get(i);
            if (shares[i] <= 0 || ledger.existsByEntryTypeAndReference(LedgerEntry.Type.SUBSCRIPTION_CREDIT, ref)) continue;
            ledger.save(new LedgerEntry(Ids.newId(), ids.get(i), LedgerEntry.Type.SUBSCRIPTION_CREDIT, shares[i], shares[i], 0, 0, currency, ref, null,
                    null, null, "Subscription revenue share " + month + " (" + seconds.get(ids.get(i)) / 60 + " min watched)", Instant.now()));
            created++;
        }
        auditor.record("revenue.subscription_share", "revenue", month.toString(), "pool=" + pool + " instructors=" + created);
        return created;
    }

    @Scheduled(cron = "0 0 2 3 * *", zone = "UTC")
    void monthlySubscriptionShare() {
        allocateSubscriptionRevenue(YearMonth.now(ZoneOffset.UTC).minusMonths(1));
    }

    // ------------------------------------------------------------------ payouts

    @Override
    public Registered register(UUID instructorUserId, String displayName, PayoutDetails details) {
        return gateway.register(instructorUserId.toString(), displayName, details);
    }

    record Earnings(long availableMinor, long pendingMinor, long lifetimeEarnedMinor, long paidOutMinor, String currency, long minPayoutMinor) {}

    @Transactional(readOnly = true)
    Earnings earnings(UUID instructorId) {
        Instant now = Instant.now();
        long earned = ledger.sumByTypes(instructorId, List.of(LedgerEntry.Type.SALE_CREDIT, LedgerEntry.Type.SUBSCRIPTION_CREDIT,
                LedgerEntry.Type.REFUND_DEBIT, LedgerEntry.Type.ADJUSTMENT));
        long paid = -ledger.sumByTypes(instructorId, List.of(LedgerEntry.Type.PAYOUT_DEBIT, LedgerEntry.Type.PAYOUT_REVERSAL));
        return new Earnings(ledger.availableBalance(instructorId, now), ledger.pendingBalance(instructorId, now), earned, paid, currency, minPayout);
    }

    /** Creates payouts for every instructor whose available balance meets the minimum. Idempotent per runKey. */
    List<Payout> runPayouts(String runKey, UUID adminId) {
        Instant now = Instant.now();
        List<Payout> created = new ArrayList<>();
        for (UUID instructorId : ledger.instructorsWithEntries()) {
            if (payouts.existsByInstructorIdAndRunKey(instructorId, runKey)) continue;
            long available = ledger.availableBalance(instructorId, now);
            if (available < minPayout) continue;
            var account = instructors.payoutAccount(instructorId);
            if (account.isEmpty()) {
                log.info("Skipping payout for {}: no payout account", instructorId);
                continue;
            }
            Payout p = payouts.save(new Payout(instructorId, available, currency, now, runKey));
            ledger.save(new LedgerEntry(Ids.newId(), instructorId, LedgerEntry.Type.PAYOUT_DEBIT, -available, 0, 0, 0, currency, p.getId().toString(),
                    null, null, p.getId(), "Payout " + runKey, now));
            try {
                var r = gateway.create(account.get().providerRef(), available, currency, p.getId().toString(), "LMS payout " + runKey);
                p.providerRef = r.id();
                p.status = Payout.Status.PROCESSING;
                applyProviderStatus(p, r);
            } catch (RuntimeException ex) {
                // Provider unavailable: leave PENDING; reconciliation retries submission.
                log.warn("Payout submission failed for {}: {}", p.getId(), ex.getMessage());
            }
            created.add(p);
        }
        auditor.record("payout.run", "payout_run", runKey, "created=" + created.size() + " by=" + adminId);
        return created;
    }

    private void applyProviderStatus(Payout p, PayoutGateway.ProviderPayout r) {
        boolean matched = r.amountMinor() == 0 || r.amountMinor() == p.amountMinor;
        reconciliations.save(new PayoutReconciliation(Ids.newId(), p.getId(), r.status(), r.amountMinor(), matched, matched ? null : "amount mismatch"));
        if (r.paid() && p.status != Payout.Status.PAID) {
            p.status = Payout.Status.PAID;
            p.paidAt = Instant.now();
            events.publishEvent(new PayoutStatusChanged(p.getId(), p.instructorId, p.amountMinor, "PAID", null));
        } else if (r.failed() && p.status != Payout.Status.FAILED) {
            p.status = Payout.Status.FAILED;
            p.failureReason = r.failureReason();
            ledger.save(new LedgerEntry(Ids.newId(), p.instructorId, LedgerEntry.Type.PAYOUT_REVERSAL, p.amountMinor, 0, 0, 0, p.currency,
                    p.getId().toString(), null, null, p.getId(), "Reversal of failed payout", Instant.now()));
            events.publishEvent(new PayoutStatusChanged(p.getId(), p.instructorId, p.amountMinor, "FAILED", r.failureReason()));
        }
    }

    @Scheduled(fixedDelayString = "PT30M", initialDelayString = "PT5M")
    void reconcilePayouts() {
        for (Payout p : payouts.findTop100ByStatus(Payout.Status.PROCESSING)) {
            try {
                applyProviderStatus(p, gateway.fetch(p.providerRef));
            } catch (RuntimeException e) {
                log.warn("Payout reconciliation failed for {}: {}", p.getId(), e.getMessage());
            }
        }
        for (Payout p : payouts.findTop100ByStatus(Payout.Status.PENDING)) {
            instructors.payoutAccount(p.instructorId).ifPresent(acc -> {
                try {
                    var r = gateway.create(acc.providerRef(), p.amountMinor, p.currency, p.getId().toString(), "LMS payout " + p.runKey);
                    p.providerRef = r.id();
                    p.status = Payout.Status.PROCESSING;
                    applyProviderStatus(p, r);
                } catch (RuntimeException e) {
                    log.warn("Payout resubmission failed for {}: {}", p.getId(), e.getMessage());
                }
            });
        }
    }

    // ------------------------------------------------------------------ admin

    CommissionRule createRule(CommissionRule.Scope scope, UUID instructorId, UUID courseId, BigDecimal pct, Instant from, Instant until, UUID by) {
        if (scope == CommissionRule.Scope.INSTRUCTOR && instructorId == null) throw ApiException.badRequest("instructor_required", "instructorId required");
        if (scope == CommissionRule.Scope.COURSE && courseId == null) throw ApiException.badRequest("course_required", "courseId required");
        CommissionRule r = rules.save(new CommissionRule(scope, instructorId, courseId, pct, from == null ? Instant.now() : from, until, by));
        auditor.record("commission.rule_created", "commission_rule", r.getId(), scope + " " + pct + "%");
        return r;
    }

    void endRule(UUID id) {
        CommissionRule r = rules.findById(id).orElseThrow(() -> ApiException.notFound("Commission rule", id));
        if (r.scope == CommissionRule.Scope.DEFAULT && rules.findByScope(CommissionRule.Scope.DEFAULT).stream().filter(x -> x.activeAt(Instant.now())).count() <= 1)
            throw ApiException.rule("default_required", "Create a new default rule before ending the current one");
        r.validUntil = Instant.now();
        auditor.record("commission.rule_ended", "commission_rule", id, null);
    }

    LedgerEntry adjust(UUID instructorId, long amount, String description, UUID adminId) {
        LedgerEntry e = ledger.save(new LedgerEntry(Ids.newId(), instructorId, LedgerEntry.Type.ADJUSTMENT, amount, 0, 0, 0, currency,
                "adj:" + Ids.newId(), null, null, null, description, Instant.now()));
        auditor.record("ledger.adjustment", "instructor", instructorId, amount + " " + description + " by " + adminId);
        return e;
    }
}
