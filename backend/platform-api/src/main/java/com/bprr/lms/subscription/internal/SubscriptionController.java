package com.bprr.lms.subscription.internal;

import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import com.bprr.lms.subscription.SubscriptionInfo;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Subscriptions")
class SubscriptionController {
    private final SubscriptionService service;
    private final SubscriptionRepository subscriptions;

    SubscriptionController(SubscriptionService service, SubscriptionRepository subscriptions) {
        this.service = service;
        this.subscriptions = subscriptions;
    }

    record PlanView(UUID id, String code, String name, String description, String billingPeriod, long priceMinor, String currency, int tier, boolean active) {
        static PlanView of(SubscriptionPlan p) {
            return new PlanView(p.getId(), p.getCode(), p.getName(), p.getDescription(), p.getBillingPeriod().name(), p.getPriceMinor(),
                    p.getCurrency(), p.getTier(), p.isActive());
        }
    }

    record PlanCodeRequest(@NotBlank @Size(max = 40) String planCode) {}

    record CreatePlanRequest(@NotBlank @Pattern(regexp = "^[A-Z0-9_]{3,40}$") String code, @NotBlank @Size(max = 120) String name,
                             @Size(max = 2000) String description, @NotNull SubscriptionPlan.Period billingPeriod, @Min(100) long priceMinor,
                             @Min(1) @Max(10) int tier, List<UUID> categoryIds) {}

    record UpdatePlanRequest(@Size(max = 120) String name, @Size(max = 2000) String description, @Min(100) Long priceMinor, Boolean active) {}

    @GetMapping("/api/v1/subscription-plans")
    List<PlanView> plans() {
        return service.activePlans().stream().map(PlanView::of).toList();
    }

    @GetMapping("/api/v1/subscriptions/me")
    ResponseEntity<SubscriptionInfo> mine(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.current(user.id()).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/api/v1/subscriptions")
    @ResponseStatus(HttpStatus.CREATED)
    SubscriptionService.ChargeResult subscribe(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody PlanCodeRequest req) {
        return service.subscribe(user.id(), req.planCode());
    }

    @PostMapping("/api/v1/subscriptions/me/renew")
    SubscriptionService.ChargeResult renew(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.renew(user.id());
    }

    @PostMapping("/api/v1/subscriptions/me/change-plan")
    SubscriptionService.ChargeResult change(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody PlanCodeRequest req) {
        return service.changePlan(user.id(), req.planCode());
    }

    @PostMapping("/api/v1/subscriptions/me/cancel")
    SubscriptionInfo cancel(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.cancel(user.id(), true);
    }

    @PostMapping("/api/v1/subscriptions/me/resume")
    SubscriptionInfo resume(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.cancel(user.id(), false);
    }

    @PostMapping("/api/v1/admin/subscription-plans")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    PlanView createPlan(@Valid @RequestBody CreatePlanRequest r) {
        return PlanView.of(service.createPlan(r.code(), r.name(), r.description(), r.billingPeriod(), r.priceMinor(), r.tier(), r.categoryIds()));
    }

    @PatchMapping("/api/v1/admin/subscription-plans/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    PlanView updatePlan(@PathVariable UUID id, @Valid @RequestBody UpdatePlanRequest r) {
        return PlanView.of(service.updatePlan(id, r.name(), r.description(), r.priceMinor(), r.active()));
    }

    @GetMapping("/api/v1/admin/subscriptions")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_VIEW + "')")
    PageResponse<SubscriptionInfo> list(@RequestParam(defaultValue = "ACTIVE") Subscription.Status status,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(subscriptions.findByStatus(status, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), service::info);
    }
}
