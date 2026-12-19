package com.bprr.lms.revenue.internal;

import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@Tag(name = "Revenue & payouts")
class RevenueController {
    private final RevenueService revenue;
    private final LedgerRepository ledger;
    private final PayoutRepository payouts;
    private final CommissionRuleRepository rules;
    private final PayoutReconciliationRepository reconciliations;

    RevenueController(RevenueService revenue, LedgerRepository ledger, PayoutRepository payouts, CommissionRuleRepository rules,
                      PayoutReconciliationRepository reconciliations) {
        this.revenue = revenue;
        this.ledger = ledger;
        this.payouts = payouts;
        this.rules = rules;
        this.reconciliations = reconciliations;
    }

    record LedgerView(UUID id, String type, long amountMinor, long grossMinor, long platformFeeMinor, long taxMinor, String currency,
                      UUID orderId, UUID courseId, UUID payoutId, String description, Instant availableAt, Instant createdAt) {
        static LedgerView of(LedgerEntry e) {
            return new LedgerView(e.id, e.entryType.name(), e.amountMinor, e.grossMinor, e.platformFeeMinor, e.taxMinor, e.currency, e.orderId,
                    e.courseId, e.payoutId, e.description, e.availableAt, e.createdAt);
        }
    }

    record PayoutView(UUID id, UUID instructorId, long amountMinor, String currency, String status, String runKey, String providerRef,
                      String failureReason, Instant createdAt, Instant paidAt) {
        static PayoutView of(Payout p) {
            return new PayoutView(p.getId(), p.instructorId, p.amountMinor, p.currency, p.status.name(), p.runKey, p.providerRef, p.failureReason,
                    p.getCreatedAt(), p.paidAt);
        }
    }

    record RuleRequest(@NotNull CommissionRule.Scope scope, UUID instructorId, UUID courseId,
                       @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal platformPercent, Instant validFrom, Instant validUntil) {}

    record RuleView(UUID id, String scope, UUID instructorId, UUID courseId, BigDecimal platformPercent, Instant validFrom, Instant validUntil) {
        static RuleView of(CommissionRule r) {
            return new RuleView(r.getId(), r.scope.name(), r.instructorId, r.courseId, r.platformPercent, r.validFrom, r.validUntil);
        }
    }

    record RunRequest(@Pattern(regexp = "^[A-Za-z0-9_-]{3,60}$") String runKey) {}

    record AdjustRequest(@NotNull UUID instructorId, long amountMinor, @NotBlank @Size(max = 300) String description) {}

    record ReconciliationView(String providerStatus, Long providerAmountMinor, boolean matched, String notes, Instant checkedAt) {}

    // instructor
    @GetMapping("/api/v1/studio/earnings")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    RevenueService.Earnings earnings(@AuthenticationPrincipal AuthenticatedUser user) {
        return revenue.earnings(user.id());
    }

    @GetMapping("/api/v1/studio/earnings/ledger")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional(readOnly = true)
    PageResponse<LedgerView> myLedger(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(ledger.findByInstructorId(user.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), LedgerView::of);
    }

    @GetMapping("/api/v1/studio/payouts")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional(readOnly = true)
    PageResponse<PayoutView> myPayouts(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(payouts.findByInstructorId(user.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), PayoutView::of);
    }

    // admin
    @GetMapping("/api/v1/admin/commission-rules")
    @PreAuthorize("hasAuthority('" + Permissions.COMMISSION_MANAGE + "')")
    @Transactional(readOnly = true)
    List<RuleView> rules() {
        return rules.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream().map(RuleView::of).toList();
    }

    @PostMapping("/api/v1/admin/commission-rules")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.COMMISSION_MANAGE + "')")
    RuleView createRule(@Valid @RequestBody RuleRequest r, @AuthenticationPrincipal AuthenticatedUser admin) {
        return RuleView.of(revenue.createRule(r.scope(), r.instructorId(), r.courseId(), r.platformPercent(), r.validFrom(), r.validUntil(), admin.id()));
    }

    @PostMapping("/api/v1/admin/commission-rules/{id}/end")
    @PreAuthorize("hasAuthority('" + Permissions.COMMISSION_MANAGE + "')")
    ResponseEntity<Void> endRule(@PathVariable UUID id) {
        revenue.endRule(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/admin/payouts")
    @PreAuthorize("hasAuthority('" + Permissions.PAYOUT_MANAGE + "')")
    @Transactional(readOnly = true)
    PageResponse<PayoutView> allPayouts(@RequestParam(defaultValue = "PROCESSING") Payout.Status status, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(payouts.findByStatus(status, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), PayoutView::of);
    }

    @PostMapping("/api/v1/admin/payouts/run")
    @PreAuthorize("hasAuthority('" + Permissions.PAYOUT_MANAGE + "')")
    List<PayoutView> run(@Valid @RequestBody RunRequest req, @RequestHeader(value = "Idempotency-Key", required = false) String key,
                         @AuthenticationPrincipal AuthenticatedUser admin) {
        String runKey = req.runKey() != null ? req.runKey() : key;
        if (runKey == null) throw ApiException.badRequest("run_key_required", "Provide runKey or an Idempotency-Key header");
        return revenue.runPayouts(runKey, admin.id()).stream().map(PayoutView::of).toList();
    }

    @GetMapping("/api/v1/admin/payouts/{id}/reconciliations")
    @PreAuthorize("hasAuthority('" + Permissions.PAYOUT_MANAGE + "')")
    @Transactional(readOnly = true)
    List<ReconciliationView> recon(@PathVariable UUID id) {
        return reconciliations.findByPayoutIdOrderByCheckedAtDesc(id).stream()
                .map(r -> new ReconciliationView(r.providerStatus, r.providerAmountMinor, r.matched, r.notes, r.checkedAt)).toList();
    }

    @PostMapping("/api/v1/admin/revenue/subscription-share")
    @PreAuthorize("hasAuthority('" + Permissions.PAYOUT_MANAGE + "')")
    Map<String, Integer> subscriptionShare(@RequestParam String month) {
        YearMonth m = YearMonth.parse(month);
        if (!m.isBefore(YearMonth.now())) throw ApiException.rule("month_not_closed", "Only closed months can be allocated");
        return Map.of("entries", revenue.allocateSubscriptionRevenue(m));
    }

    @PostMapping("/api/v1/admin/ledger/adjustments")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.PAYOUT_MANAGE + "')")
    LedgerView adjust(@Valid @RequestBody AdjustRequest r, @AuthenticationPrincipal AuthenticatedUser admin) {
        return LedgerView.of(revenue.adjust(r.instructorId(), r.amountMinor(), r.description(), admin.id()));
    }
}
