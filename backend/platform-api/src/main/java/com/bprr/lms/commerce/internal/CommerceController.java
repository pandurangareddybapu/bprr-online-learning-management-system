package com.bprr.lms.commerce.internal;

import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.payment.CheckoutSession;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Slugs;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Permissions;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.Operation;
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

import java.time.Instant;
import java.util.*;

@RestController
@Tag(name = "Commerce")
class CommerceController {
    private final CommerceService commerce;
    private final OrderRepository orders;
    private final RefundRepository refunds;
    private final CouponRepository coupons;
    private final PromotionRepository promotions;
    private final BundleRepository bundles;
    private final CatalogApi catalog;
    private final Auditor auditor;

    CommerceController(CommerceService commerce, OrderRepository orders, RefundRepository refunds, CouponRepository coupons,
                       PromotionRepository promotions, BundleRepository bundles, CatalogApi catalog, Auditor auditor) {
        this.commerce = commerce;
        this.orders = orders;
        this.refunds = refunds;
        this.coupons = coupons;
        this.promotions = promotions;
        this.bundles = bundles;
        this.catalog = catalog;
        this.auditor = auditor;
    }

    record QuoteLine(UUID courseId, UUID bundleId, String title, long listPriceMinor, long discountMinor, long finalPriceMinor, long taxMinor, String promotion) {}

    record QuoteView(List<QuoteLine> lines, long subtotalMinor, long discountMinor, long taxMinor, long totalMinor, String couponCode, String couponError) {}

    record CartView(List<UUID> courseIds, List<UUID> bundleIds, QuoteView quote) {}

    record CartItemRequest(UUID courseId, UUID bundleId) {}

    record CheckoutRequest(@Size(max = 50) List<UUID> courseIds, @Size(max = 10) List<UUID> bundleIds, boolean fromCart,
                           @Size(max = 40) String couponCode) {}

    record OrderItemView(UUID id, UUID courseId, UUID bundleId, String title, long listPriceMinor, long discountMinor, long finalPriceMinor,
                         long taxMinor, boolean refunded) {}

    record RefundView(UUID id, UUID orderId, UUID userId, long amountMinor, List<UUID> itemIds, String reason, String status, String note,
                      Instant createdAt, Instant processedAt) {}

    record OrderView(UUID id, String orderNumber, String status, long subtotalMinor, long discountMinor, long taxMinor, long totalMinor,
                     long refundedMinor, String currency, String couponCode, UUID paymentId, Instant createdAt, Instant paidAt,
                     List<OrderItemView> items, List<RefundView> refunds) {}

    record CheckoutView(OrderView order, CheckoutSession payment) {}

    record RefundRequest(@Size(max = 50) List<UUID> itemIds, @NotBlank @Size(min = 5, max = 500) String reason) {}

    record DecisionRequest(boolean approve, @NotBlank @Size(max = 500) String note) {}

    record CouponRequest(@NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,40}$") String code, @NotNull Coupon.DiscountType discountType,
                         @Positive long discountValue, @Positive Integer maxRedemptions, @Min(1) Integer perUserLimit, @PositiveOrZero Long minOrderMinor,
                         UUID courseId, Instant validFrom, Instant validUntil) {}

    record CouponView(UUID id, String code, String discountType, long discountValue, Integer maxRedemptions, int redemptionsCount,
                      int perUserLimit, long minOrderMinor, UUID courseId, UUID instructorId, Instant validFrom, Instant validUntil, boolean active) {
        static CouponView of(Coupon c) {
            return new CouponView(c.getId(), c.code, c.discountType.name(), c.discountValue, c.maxRedemptions, c.redemptionsCount, c.perUserLimit,
                    c.minOrderMinor, c.courseId, c.instructorId, c.validFrom, c.validUntil, c.active);
        }
    }

    record PromotionRequest(@NotBlank @Size(max = 120) String name, @Min(1) @Max(90) int discountPercent, UUID categoryId,
                            @NotNull Instant startsAt, @NotNull Instant endsAt) {}

    record PromotionView(UUID id, String name, int discountPercent, UUID categoryId, Instant startsAt, Instant endsAt, boolean active) {
        static PromotionView of(Promotion p) {
            return new PromotionView(p.getId(), p.name, p.discountPercent, p.categoryId, p.startsAt, p.endsAt, p.active);
        }
    }

    record BundleRequest(@NotBlank @Size(max = 200) String title, @Size(max = 5000) String description, @Positive long priceMinor,
                         @NotEmpty @Size(min = 2, max = 20) Set<UUID> courseIds, Boolean active) {}

    record BundleView(UUID id, String slug, String title, String description, long priceMinor, long separatePriceMinor, String currency,
                      boolean active, List<CourseInfo> courses) {}

    // ---------------------------------------------------------------- pricing & cart

    @GetMapping("/api/v1/pricing/quote")
    QuoteView quote(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(required = false) List<UUID> courseIds,
                    @RequestParam(required = false) List<UUID> bundleIds, @RequestParam(required = false) String couponCode) {
        return CommerceService.quoteView(commerce.quote(user.id(), Optional.ofNullable(courseIds).orElse(List.of()),
                Optional.ofNullable(bundleIds).orElse(List.of()), couponCode, false));
    }

    private CartView cartView(UUID userId, Cart cart, String coupon) {
        List<UUID> c = cart.items.stream().map(i -> i.courseId).filter(Objects::nonNull).toList();
        List<UUID> b = cart.items.stream().map(i -> i.bundleId).filter(Objects::nonNull).toList();
        QuoteView q = c.isEmpty() && b.isEmpty() ? null : CommerceService.quoteView(commerce.quote(userId, c, b, coupon, false));
        return new CartView(c, b, q);
    }

    @GetMapping("/api/v1/cart")
    @Transactional
    CartView cart(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(required = false) String couponCode) {
        return cartView(user.id(), commerce.cart(user.id()), couponCode);
    }

    @PostMapping("/api/v1/cart/items")
    @Transactional
    CartView add(@AuthenticationPrincipal AuthenticatedUser user, @RequestBody CartItemRequest req) {
        return cartView(user.id(), commerce.addToCart(user.id(), req.courseId(), req.bundleId()), null);
    }

    @DeleteMapping("/api/v1/cart/items/{ref}")
    @Transactional
    CartView remove(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID ref) {
        return cartView(user.id(), commerce.removeFromCart(user.id(), ref), null);
    }

    // ---------------------------------------------------------------- checkout & orders

    @Operation(summary = "Create an order and a provider payment. Requires an Idempotency-Key header; retries return the same order.")
    @PostMapping("/api/v1/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    CheckoutView checkout(@AuthenticationPrincipal AuthenticatedUser user, @RequestHeader(value = "Idempotency-Key", required = false) String key,
                          @Valid @RequestBody CheckoutRequest req) {
        return commerce.checkout(user.id(), key, req);
    }

    @GetMapping("/api/v1/me/orders")
    @Transactional(readOnly = true)
    PageResponse<OrderView> myOrders(@AuthenticationPrincipal AuthenticatedUser user, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(orders.findByUserId(user.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), commerce::orderView);
    }

    @GetMapping("/api/v1/me/orders/{orderId}")
    @Transactional(readOnly = true)
    OrderView myOrder(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId) {
        return commerce.orderView(commerce.owned(orderId, user.id()));
    }

    @PostMapping("/api/v1/me/orders/{orderId}/refunds")
    @ResponseStatus(HttpStatus.CREATED)
    RefundView refund(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID orderId, @Valid @RequestBody RefundRequest req) {
        return commerce.requestRefund(user.id(), orderId, req.itemIds(), req.reason());
    }

    // ---------------------------------------------------------------- bundles

    private BundleView bundleView(Bundle b) {
        Map<UUID, CourseInfo> courses = catalog.findCourses(b.courseIds);
        long separate = courses.values().stream().mapToLong(CourseInfo::priceMinor).sum();
        return new BundleView(b.getId(), b.slug, b.title, b.description, b.priceMinor, separate, b.currency, b.active,
                courses.values().stream().sorted(Comparator.comparing(CourseInfo::title)).toList());
    }

    @GetMapping("/api/v1/bundles")
    @Transactional(readOnly = true)
    List<BundleView> bundles() {
        return bundles.findByActiveTrueOrderByTitleAsc().stream().map(this::bundleView).toList();
    }

    @GetMapping("/api/v1/bundles/{slug}")
    @Transactional(readOnly = true)
    BundleView bundle(@PathVariable String slug) {
        return bundles.findBySlug(slug).filter(b -> b.active).map(this::bundleView).orElseThrow(() -> ApiException.notFound("Bundle", slug));
    }

    @PostMapping("/api/v1/admin/bundles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    BundleView createBundle(@Valid @RequestBody BundleRequest req) {
        String slug = Slugs.slugify(req.title());
        if (bundles.findBySlug(slug).isPresent()) throw ApiException.conflict("slug_taken", "Bundle with this title exists");
        Bundle b = new Bundle(slug, req.title());
        applyBundle(b, req);
        return bundleView(bundles.save(b));
    }

    @PutMapping("/api/v1/admin/bundles/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    BundleView updateBundle(@PathVariable UUID id, @Valid @RequestBody BundleRequest req) {
        Bundle b = bundles.findById(id).orElseThrow(() -> ApiException.notFound("Bundle", id));
        b.title = req.title();
        applyBundle(b, req);
        return bundleView(b);
    }

    private void applyBundle(Bundle b, BundleRequest req) {
        var courses = catalog.findCourses(req.courseIds());
        if (courses.size() != req.courseIds().size() || courses.values().stream().anyMatch(c -> !c.published()))
            throw ApiException.badRequest("invalid_courses", "All bundle courses must exist and be published");
        b.description = req.description();
        b.priceMinor = req.priceMinor();
        b.courseIds.clear();
        b.courseIds.addAll(req.courseIds());
        if (req.active() != null) b.active = req.active();
        auditor.record("bundle.saved", "bundle", b.getId(), b.title + " " + b.priceMinor);
    }

    // ---------------------------------------------------------------- coupons (admin: any scope; instructor: own courses only)

    @PostMapping("/api/v1/studio/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional
    CouponView createCoupon(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CouponRequest req) {
        Coupon c = buildCoupon(req, user);
        if (!user.isAdmin()) {
            c.instructorId = user.id();
            if (req.courseId() != null) catalog.assertCanEdit(req.courseId(), user.id(), false);
            if (req.discountType() == Coupon.DiscountType.PERCENT && req.discountValue() > 90)
                throw ApiException.badRequest("discount_too_high", "Instructor coupons may discount at most 90%");
        }
        auditor.record("coupon.created", "coupon", c.getId(), c.code);
        return CouponView.of(coupons.save(c));
    }

    @GetMapping("/api/v1/studio/coupons")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional(readOnly = true)
    List<CouponView> myCoupons(@AuthenticationPrincipal AuthenticatedUser user) {
        return coupons.findByInstructorIdOrderByCreatedAtDesc(user.id()).stream().map(CouponView::of).toList();
    }

    @GetMapping("/api/v1/admin/coupons")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional(readOnly = true)
    PageResponse<CouponView> allCoupons(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(coupons.findAll(Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), CouponView::of);
    }

    @PostMapping("/api/v1/admin/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    CouponView adminCoupon(@AuthenticationPrincipal AuthenticatedUser user, @Valid @RequestBody CouponRequest req) {
        Coupon c = coupons.save(buildCoupon(req, user));
        auditor.record("coupon.created", "coupon", c.getId(), c.code);
        return CouponView.of(c);
    }

    @PostMapping("/api/v1/studio/coupons/{id}/deactivate")
    @PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")
    @Transactional
    CouponView deactivate(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        Coupon c = coupons.findById(id).filter(x -> user.isAdmin() || user.id().equals(x.instructorId))
                .orElseThrow(() -> ApiException.notFound("Coupon", id));
        c.active = false;
        return CouponView.of(c);
    }

    private Coupon buildCoupon(CouponRequest req, AuthenticatedUser user) {
        if (coupons.findByCode(req.code()).isPresent()) throw ApiException.conflict("code_taken", "Coupon code already exists");
        if (req.discountType() == Coupon.DiscountType.PERCENT && req.discountValue() > 100)
            throw ApiException.badRequest("invalid_discount", "Percent discount must be <= 100");
        Coupon c = new Coupon(req.code(), req.discountType(), req.discountValue());
        c.maxRedemptions = req.maxRedemptions();
        if (req.perUserLimit() != null) c.perUserLimit = req.perUserLimit();
        if (req.minOrderMinor() != null) c.minOrderMinor = req.minOrderMinor();
        c.courseId = req.courseId();
        if (req.validFrom() != null) c.validFrom = req.validFrom();
        c.validUntil = req.validUntil();
        c.createdBy = user.id();
        return c;
    }

    // ---------------------------------------------------------------- promotions & admin views

    @GetMapping("/api/v1/admin/promotions")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional(readOnly = true)
    List<PromotionView> promotions() {
        return promotions.findAll(Sort.by(Sort.Direction.DESC, "startsAt")).stream().map(PromotionView::of).toList();
    }

    @PostMapping("/api/v1/admin/promotions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    PromotionView createPromotion(@Valid @RequestBody PromotionRequest req) {
        if (!req.endsAt().isAfter(req.startsAt())) throw ApiException.badRequest("invalid_window", "endsAt must be after startsAt");
        Promotion p = promotions.save(new Promotion(req.name(), req.discountPercent(), req.categoryId(), req.startsAt(), req.endsAt()));
        auditor.record("promotion.created", "promotion", p.getId(), req.name() + " " + req.discountPercent() + "%");
        return PromotionView.of(p);
    }

    @PostMapping("/api/v1/admin/promotions/{id}/deactivate")
    @PreAuthorize("hasAuthority('" + Permissions.CATALOG_MANAGE + "')")
    @Transactional
    PromotionView endPromotion(@PathVariable UUID id) {
        Promotion p = promotions.findById(id).orElseThrow(() -> ApiException.notFound("Promotion", id));
        p.active = false;
        return PromotionView.of(p);
    }

    @GetMapping("/api/v1/admin/orders")
    @PreAuthorize("hasAuthority('" + Permissions.REPORT_VIEW + "')")
    @Transactional(readOnly = true)
    PageResponse<OrderView> adminOrders(@RequestParam(defaultValue = "PAID") Order.Status status, @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(orders.findByStatus(status, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))), commerce::orderView);
    }

    @GetMapping("/api/v1/admin/refunds")
    @PreAuthorize("hasAuthority('" + Permissions.REFUND_APPROVE + "')")
    @Transactional(readOnly = true)
    PageResponse<RefundView> adminRefunds(@RequestParam(defaultValue = "REQUESTED") Refund.Status status, @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(refunds.findByStatus(status, Paging.of(page, size, Sort.by("createdAt"))), CommerceService::refundView);
    }

    @PostMapping("/api/v1/admin/refunds/{id}/decision")
    @PreAuthorize("hasAuthority('" + Permissions.REFUND_APPROVE + "')")
    RefundView decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest req, @AuthenticationPrincipal AuthenticatedUser admin) {
        return commerce.decide(id, admin.id(), req.approve(), req.note());
    }
}
