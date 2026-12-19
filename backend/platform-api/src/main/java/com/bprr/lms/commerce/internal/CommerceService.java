package com.bprr.lms.commerce.internal;

import com.bprr.lms.catalog.CatalogApi;
import com.bprr.lms.catalog.CourseInfo;
import com.bprr.lms.commerce.OrderPaid;
import com.bprr.lms.commerce.OrderRefunded;
import com.bprr.lms.commerce.RefundDecided;
import com.bprr.lms.learning.EnrollmentInfo;
import com.bprr.lms.learning.EnrollmentSource;
import com.bprr.lms.learning.LearningApi;
import com.bprr.lms.payment.*;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import static com.bprr.lms.commerce.internal.CommerceController.*;

@Service
@Transactional
class CommerceService {
    private static final Logger log = LoggerFactory.getLogger(CommerceService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_ITEMS = 50;

    private final CartRepository carts;
    private final BundleRepository bundles;
    private final CouponRepository coupons;
    private final PromotionRepository promotions;
    private final OrderRepository orders;
    private final CouponRedemptionRepository redemptions;
    private final RefundRepository refunds;
    private final CatalogApi catalog;
    private final LearningApi learning;
    private final PaymentApi payments;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final MeterRegistry meters;
    private final BigDecimal gstRate;
    private final int refundWindowDays;
    private final int refundMaxProgress;
    private final String currency;

    CommerceService(CartRepository carts, BundleRepository bundles, CouponRepository coupons, PromotionRepository promotions, OrderRepository orders,
                    CouponRedemptionRepository redemptions, RefundRepository refunds, CatalogApi catalog, LearningApi learning, PaymentApi payments,
                    ApplicationEventPublisher events, Auditor auditor, MeterRegistry meters,
                    @Value("${lms.commerce.gst-rate-percent}") BigDecimal gstRate, @Value("${lms.commerce.refund-window-days}") int refundWindowDays,
                    @Value("${lms.commerce.refund-max-progress-percent}") int refundMaxProgress, @Value("${lms.payments.currency}") String currency) {
        this.carts = carts;
        this.bundles = bundles;
        this.coupons = coupons;
        this.promotions = promotions;
        this.orders = orders;
        this.redemptions = redemptions;
        this.refunds = refunds;
        this.catalog = catalog;
        this.learning = learning;
        this.payments = payments;
        this.events = events;
        this.auditor = auditor;
        this.meters = meters;
        this.gstRate = gstRate;
        this.refundWindowDays = refundWindowDays;
        this.refundMaxProgress = refundMaxProgress;
        this.currency = currency;
    }

    // ------------------------------------------------------------------ pricing

    PricingEngine.Quote quote(UUID userId, Collection<UUID> courseIds, Collection<UUID> bundleIds, String couponCode, boolean strict) {
        if (courseIds.size() + bundleIds.size() == 0) throw ApiException.badRequest("empty", "No items to price");
        if (courseIds.size() + bundleIds.size() > MAX_ITEMS) throw ApiException.badRequest("too_many_items", "At most " + MAX_ITEMS + " items");
        List<Bundle> bundleEntities = bundleIds.stream().map(id -> bundles.findById(id).filter(b -> b.active)
                .orElseThrow(() -> ApiException.notFound("Bundle", id))).toList();
        Set<UUID> allCourseIds = new HashSet<>(courseIds);
        bundleEntities.forEach(b -> allCourseIds.addAll(b.courseIds));
        Map<UUID, CourseInfo> info = catalog.findCourses(allCourseIds);
        Set<UUID> inBundles = bundleEntities.stream().flatMap(b -> b.courseIds.stream()).collect(Collectors.toSet());
        List<PricingEngine.CourseItem> courseItems = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(courseIds)) {
            if (inBundles.contains(id)) continue; // already covered by a bundle in the same checkout
            courseItems.add(item(info, id, userId, strict));
        }
        List<PricingEngine.BundleItem> bundleItems = bundleEntities.stream().map(b -> new PricingEngine.BundleItem(b.getId(), b.title, b.priceMinor,
                b.courseIds.stream().sorted().map(id -> item(info, id, userId, false)).toList())).toList();
        Instant now = Instant.now();
        var promos = promotions.activeAt(now).stream().map(p -> new PricingEngine.PromotionRule(p.name, p.discountPercent, p.categoryId)).toList();
        PricingEngine.CouponRule rule = null;
        String couponError = null;
        if (couponCode != null && !couponCode.isBlank()) {
            Optional<Coupon> c = coupons.findByCode(couponCode.trim());
            if (c.isEmpty() || !c.get().usableAt(now)) couponError = "Coupon is invalid or expired";
            else if (userId != null && redemptions.countByCouponIdAndUserId(c.get().getId(), userId) >= c.get().perUserLimit)
                couponError = "Coupon already used";
            else rule = new PricingEngine.CouponRule(c.get().getId(), c.get().code, c.get().discountType == Coupon.DiscountType.PERCENT,
                        c.get().discountValue, c.get().courseId, c.get().instructorId, c.get().minOrderMinor);
        }
        var q = PricingEngine.price(courseItems, bundleItems, promos, rule, gstRate);
        if (couponError != null) q = new PricingEngine.Quote(q.lines(), q.subtotalMinor(), q.discountMinor(), q.taxMinor(), q.totalMinor(), null, couponError);
        if (strict && q.couponError() != null) throw ApiException.rule("invalid_coupon", q.couponError());
        return q;
    }

    private PricingEngine.CourseItem item(Map<UUID, CourseInfo> info, UUID id, UUID userId, boolean strict) {
        CourseInfo c = info.get(id);
        if (c == null || !c.published()) throw ApiException.rule("course_unavailable", "Course " + id + " is not available for purchase");
        if (strict && userId != null) {
            if (c.instructorId().equals(userId)) throw ApiException.rule("own_course", "You cannot purchase your own course");
            if (learning.hasAccess(userId, id)) throw ApiException.rule("already_owned", "You already have access to '" + c.title() + "'");
        }
        return new PricingEngine.CourseItem(c.id(), c.instructorId(), c.categoryId(), c.title(), c.priceMinor());
    }

    // ------------------------------------------------------------------ cart

    Cart cart(UUID userId) {
        return carts.findByUserId(userId).orElseGet(() -> carts.save(new Cart(userId)));
    }

    Cart addToCart(UUID userId, UUID courseId, UUID bundleId) {
        if ((courseId == null) == (bundleId == null)) throw ApiException.badRequest("invalid_item", "Provide exactly one of courseId or bundleId");
        Cart cart = cart(userId);
        if (cart.items.size() >= MAX_ITEMS) throw ApiException.rule("cart_full", "Cart is full");
        if (courseId != null) {
            CourseInfo c = catalog.findCourse(courseId).filter(CourseInfo::published).orElseThrow(() -> ApiException.notFound("Course", courseId));
            if (c.free()) throw ApiException.rule("free_course", "Free courses can be enrolled in directly");
            if (learning.hasAccess(userId, courseId)) throw ApiException.rule("already_owned", "You already have access to this course");
            if (cart.items.stream().noneMatch(i -> courseId.equals(i.courseId))) cart.items.add(new CartItem(Ids.newId(), cart, courseId, null));
        } else {
            bundles.findById(bundleId).filter(b -> b.active).orElseThrow(() -> ApiException.notFound("Bundle", bundleId));
            if (cart.items.stream().noneMatch(i -> bundleId.equals(i.bundleId))) cart.items.add(new CartItem(Ids.newId(), cart, null, bundleId));
        }
        return cart;
    }

    Cart removeFromCart(UUID userId, UUID itemRef) {
        Cart cart = cart(userId);
        cart.items.removeIf(i -> itemRef.equals(i.courseId) || itemRef.equals(i.bundleId) || itemRef.equals(i.id));
        return cart;
    }

    // ------------------------------------------------------------------ checkout

    CheckoutView checkout(UUID userId, String idempotencyKey, CheckoutRequest req) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100)
            throw ApiException.badRequest("idempotency_key_required", "Idempotency-Key header (1-100 chars) is required");
        Optional<Order> existing = orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) return checkoutView(existing.get());

        List<UUID> courseIds = new ArrayList<>(Optional.ofNullable(req.courseIds()).orElse(List.of()));
        List<UUID> bundleIds = new ArrayList<>(Optional.ofNullable(req.bundleIds()).orElse(List.of()));
        if (req.fromCart()) {
            Cart cart = cart(userId);
            cart.items.forEach(i -> { if (i.courseId != null) courseIds.add(i.courseId); else bundleIds.add(i.bundleId); });
        }
        PricingEngine.Quote q = quote(userId, courseIds, bundleIds, req.couponCode(), true);

        Order o = new Order(orderNumber(), userId, idempotencyKey, currency);
        o.subtotalMinor = q.subtotalMinor();
        o.discountMinor = q.discountMinor();
        o.taxMinor = q.taxMinor();
        o.totalMinor = q.totalMinor();
        if (q.couponCode() != null) {
            o.couponCode = q.couponCode();
            o.couponId = coupons.findByCode(q.couponCode()).map(Coupon::getId).orElse(null);
        }
        for (var l : q.lines())
            o.items.add(new OrderItem(Ids.newId(), o, l.courseId(), l.bundleId(), l.instructorId(), l.title(), l.listPriceMinor(), l.discountMinor(),
                    l.finalPriceMinor(), l.taxMinor()));
        orders.saveAndFlush(o);
        auditor.record("order.created", "order", o.getId(), o.orderNumber + " total=" + o.totalMinor);
        meters.counter("lms.orders.created").increment();

        if (o.totalMinor == 0) {
            fulfil(o);
            return checkoutView(o);
        }
        CheckoutSession session = payments.createPayment(PaymentReference.ORDER, o.getId(), userId, o.totalMinor, currency, o.orderNumber);
        o.paymentId = session.paymentId();
        return new CheckoutView(orderView(o), session);
    }

    private CheckoutView checkoutView(Order o) {
        CheckoutSession session = o.status == Order.Status.PENDING_PAYMENT && o.paymentId != null ? payments.checkoutSession(o.paymentId) : null;
        return new CheckoutView(orderView(o), session);
    }

    private static String orderNumber() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder("ORD-").append(LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE)).append('-');
        for (int i = 0; i < 6; i++) sb.append(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        return sb.toString();
    }

    @ApplicationModuleListener
    void on(PaymentCaptured e) {
        if (e.reference() != PaymentReference.ORDER) return;
        orders.findById(e.referenceId()).filter(o -> o.status == Order.Status.PENDING_PAYMENT || o.status == Order.Status.FAILED).ifPresent(o -> {
            if (o.totalMinor != e.amountMinor()) log.error("Captured amount {} differs from order total {} for {}", e.amountMinor(), o.totalMinor, o.orderNumber);
            o.paymentId = e.paymentId();
            fulfil(o);
        });
    }

    @ApplicationModuleListener
    void on(PaymentFailed e) {
        if (e.reference() != PaymentReference.ORDER) return;
        orders.findById(e.referenceId()).filter(o -> o.status == Order.Status.PENDING_PAYMENT).ifPresent(o -> {
            o.status = Order.Status.FAILED;
            auditor.record("order.payment_failed", "order", o.getId(), e.reason());
        });
    }

    private void fulfil(Order o) {
        o.status = Order.Status.PAID;
        o.paidAt = Instant.now();
        if (o.couponId != null && !redemptions.existsByOrderId(o.getId())) {
            if (coupons.incrementRedemptions(o.couponId) == 0) log.warn("Coupon {} over-redeemed by paid order {}", o.couponCode, o.orderNumber);
            redemptions.save(new CouponRedemption(Ids.newId(), o.couponId, o.userId, o.getId()));
        }
        for (OrderItem i : o.items)
            learning.grantAccess(o.userId, i.courseId, i.bundleId == null ? EnrollmentSource.PURCHASE : EnrollmentSource.BUNDLE, "order-item:" + i.id);
        carts.findByUserId(o.userId).ifPresent(c -> c.items.removeIf(ci -> o.items.stream()
                .anyMatch(oi -> Objects.equals(oi.courseId, ci.courseId) || (ci.bundleId != null && ci.bundleId.equals(oi.bundleId)))));
        meters.counter("lms.orders.paid").increment();
        auditor.record("order.paid", "order", o.getId(), o.orderNumber);
        events.publishEvent(new OrderPaid(o.getId(), o.orderNumber, o.userId, o.totalMinor, o.currency, o.paidAt, o.items.stream()
                .map(i -> new OrderPaid.Line(i.id, i.courseId, i.instructorId, i.title, i.finalPriceMinor, i.taxMinor)).toList()));
    }

    // ------------------------------------------------------------------ orders & refunds

    Order owned(UUID orderId, UUID userId) {
        return orders.findById(orderId).filter(o -> o.userId.equals(userId)).orElseThrow(() -> ApiException.notFound("Order", orderId));
    }

    RefundView requestRefund(UUID userId, UUID orderId, List<UUID> itemIds, String reason) {
        Order o = owned(orderId, userId);
        if (o.status != Order.Status.PAID && o.status != Order.Status.PARTIALLY_REFUNDED) throw ApiException.rule("not_refundable", "Order is not refundable");
        Set<UUID> pending = refunds.findByOrderId(orderId).stream()
                .filter(r -> r.status == Refund.Status.REQUESTED || r.status == Refund.Status.PROCESSING)
                .flatMap(r -> r.itemIds.stream()).collect(Collectors.toSet());
        List<OrderItem> items = (itemIds == null || itemIds.isEmpty()) ? o.items.stream().filter(i -> !i.refunded && !pending.contains(i.id)).toList()
                : itemIds.stream().map(id -> o.items.stream().filter(i -> i.id.equals(id)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("invalid_item", "Item " + id + " is not in this order"))).toList();
        if (items.isEmpty()) throw ApiException.rule("nothing_to_refund", "No refundable items");
        for (OrderItem i : items)
            if (i.refunded || pending.contains(i.id)) throw ApiException.conflict("already_requested", "Item '" + i.title + "' already refunded or pending");
        long amount = items.stream().mapToLong(i -> i.finalPriceMinor).sum();
        if (amount == 0) throw ApiException.rule("nothing_to_refund", "Free items cannot be refunded");
        Refund r = refunds.save(new Refund(orderId, userId, amount, items.stream().map(i -> i.id).toList(), reason));
        auditor.record("refund.requested", "refund", r.getId(), o.orderNumber + " " + amount);
        if (withinPolicy(o, items)) approve(r, null, "Auto-approved within refund policy");
        return refundView(r);
    }

    boolean withinPolicy(Order o, List<OrderItem> items) {
        if (o.paidAt == null || o.paidAt.plus(Duration.ofDays(refundWindowDays)).isBefore(Instant.now())) return false;
        return items.stream().allMatch(i -> learning.enrollment(o.userId, i.courseId).map(EnrollmentInfo::progressPercent).orElse(0) <= refundMaxProgress);
    }

    RefundView decide(UUID refundId, UUID adminId, boolean approve, String note) {
        Refund r = refunds.findById(refundId).orElseThrow(() -> ApiException.notFound("Refund", refundId));
        if (r.status != Refund.Status.REQUESTED) throw ApiException.rule("invalid_state", "Refund is " + r.status);
        if (approve) approve(r, adminId, note);
        else {
            r.status = Refund.Status.REJECTED;
            r.decidedBy = adminId;
            r.decisionNote = note;
            r.decidedAt = Instant.now();
            auditor.record("refund.rejected", "refund", r.getId(), note);
            events.publishEvent(new RefundDecided(r.getId(), r.orderId, r.userId, "REJECTED", r.amountMinor, note));
        }
        return refundView(r);
    }

    private void approve(Refund r, UUID adminId, String note) {
        Order o = orders.findById(r.orderId).orElseThrow();
        r.status = Refund.Status.PROCESSING;
        r.decidedBy = adminId;
        r.decisionNote = note;
        r.decidedAt = Instant.now();
        auditor.record("refund.approved", "refund", r.getId(), note);
        if (o.paymentId == null) { // fully discounted order: nothing to return to the provider
            settle(r, true, null, null);
            return;
        }
        r.providerRefundId = payments.refund(o.paymentId, r.amountMinor, r.reason, r.getId());
    }

    @ApplicationModuleListener
    void on(RefundSettled e) {
        if (e.refundRequestId() == null) return;
        refunds.findById(e.refundRequestId()).filter(r -> r.status == Refund.Status.PROCESSING || r.status == Refund.Status.REQUESTED)
                .ifPresent(r -> settle(r, e.succeeded(), e.providerRefundId(), e.reason()));
    }

    private void settle(Refund r, boolean ok, String providerRefundId, String reason) {
        if (providerRefundId != null) r.providerRefundId = providerRefundId;
        if (!ok) {
            r.status = Refund.Status.FAILED;
            r.decisionNote = reason;
            events.publishEvent(new RefundDecided(r.getId(), r.orderId, r.userId, "FAILED", r.amountMinor, reason));
            return;
        }
        Order o = orders.findById(r.orderId).orElseThrow();
        r.status = Refund.Status.PROCESSED;
        r.processedAt = Instant.now();
        List<OrderRefunded.Line> lines = new ArrayList<>();
        for (OrderItem i : o.items) {
            if (!r.itemIds.contains(i.id) || i.refunded) continue;
            i.refunded = true;
            learning.revokeAccess(o.userId, i.courseId, "order-item:" + i.id, "refunded");
            lines.add(new OrderRefunded.Line(i.id, i.courseId, i.instructorId, i.finalPriceMinor, i.taxMinor));
        }
        o.applyRefund(r.amountMinor);
        meters.counter("lms.refunds.processed").increment();
        auditor.record("refund.processed", "refund", r.getId(), o.orderNumber);
        events.publishEvent(new RefundDecided(r.getId(), r.orderId, r.userId, "PROCESSED", r.amountMinor, null));
        events.publishEvent(new OrderRefunded(o.getId(), r.getId(), o.userId, r.amountMinor, lines));
    }

    // ------------------------------------------------------------------ views

    OrderView orderView(Order o) {
        return new OrderView(o.getId(), o.orderNumber, o.status.name(), o.subtotalMinor, o.discountMinor, o.taxMinor, o.totalMinor, o.refundedMinor,
                o.currency, o.couponCode, o.paymentId, o.getCreatedAt(), o.paidAt,
                o.items.stream().map(i -> new OrderItemView(i.id, i.courseId, i.bundleId, i.title, i.listPriceMinor, i.discountMinor,
                        i.finalPriceMinor, i.taxMinor, i.refunded)).toList(),
                refunds.findByOrderId(o.getId()).stream().map(CommerceService::refundView).toList());
    }

    static RefundView refundView(Refund r) {
        return new RefundView(r.getId(), r.orderId, r.userId, r.amountMinor, r.itemIds, r.reason, r.status.name(), r.decisionNote,
                r.getCreatedAt(), r.processedAt);
    }

    static QuoteView quoteView(PricingEngine.Quote q) {
        return new QuoteView(q.lines().stream().map(l -> new QuoteLine(l.courseId(), l.bundleId(), l.title(), l.listPriceMinor(),
                l.discountMinor(), l.finalPriceMinor(), l.taxMinor(), l.promotion())).toList(), q.subtotalMinor(), q.discountMinor(), q.taxMinor(),
                q.totalMinor(), q.couponCode(), q.couponError());
    }
}
