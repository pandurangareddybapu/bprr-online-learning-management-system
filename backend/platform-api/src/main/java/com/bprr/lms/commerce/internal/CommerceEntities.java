package com.bprr.lms.commerce.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "carts")
class Cart extends BaseEntity {
    @Column(name = "user_id") UUID userId;
    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("addedAt")
    List<CartItem> items = new ArrayList<>();

    protected Cart() {}

    Cart(UUID userId) { this.userId = userId; }
}

@Entity
@Table(name = "cart_items")
class CartItem {
    @Id UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "cart_id") Cart cart;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "bundle_id") UUID bundleId;
    @Column(name = "added_at") Instant addedAt;

    protected CartItem() {}

    CartItem(UUID id, Cart cart, UUID courseId, UUID bundleId) {
        this.id = id;
        this.cart = cart;
        this.courseId = courseId;
        this.bundleId = bundleId;
        this.addedAt = Instant.now();
    }
}

@Entity
@Table(name = "bundles")
class Bundle extends BaseEntity {
    String slug;
    String title;
    String description;
    @Column(name = "price_minor") long priceMinor;
    String currency = "INR";
    boolean active = true;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "bundle_courses", joinColumns = @JoinColumn(name = "bundle_id"))
    @Column(name = "course_id")
    Set<UUID> courseIds = new HashSet<>();

    protected Bundle() {}

    Bundle(String slug, String title) {
        this.slug = slug;
        this.title = title;
    }
}

@Entity
@Table(name = "coupons")
class Coupon extends BaseEntity {
    enum DiscountType { PERCENT, FIXED }

    String code;
    @Enumerated(EnumType.STRING) @Column(name = "discount_type") DiscountType discountType;
    @Column(name = "discount_value") long discountValue;
    @Column(name = "max_redemptions") Integer maxRedemptions;
    @Column(name = "redemptions_count") int redemptionsCount;
    @Column(name = "per_user_limit") int perUserLimit = 1;
    @Column(name = "min_order_minor") long minOrderMinor;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "instructor_id") UUID instructorId;
    @Column(name = "valid_from") Instant validFrom;
    @Column(name = "valid_until") Instant validUntil;
    boolean active = true;
    @Column(name = "created_by") UUID createdBy;

    protected Coupon() {}

    Coupon(String code, DiscountType type, long value) {
        this.code = code.toUpperCase();
        this.discountType = type;
        this.discountValue = value;
        this.validFrom = Instant.now();
    }

    boolean usableAt(Instant now) {
        return active && !validFrom.isAfter(now) && (validUntil == null || validUntil.isAfter(now))
                && (maxRedemptions == null || redemptionsCount < maxRedemptions);
    }
}

@Entity
@Table(name = "promotions")
class Promotion extends BaseEntity {
    String name;
    @Column(name = "discount_percent") int discountPercent;
    @Column(name = "category_id") UUID categoryId;
    @Column(name = "starts_at") Instant startsAt;
    @Column(name = "ends_at") Instant endsAt;
    boolean active = true;

    protected Promotion() {}

    Promotion(String name, int percent, UUID categoryId, Instant startsAt, Instant endsAt) {
        this.name = name;
        this.discountPercent = percent;
        this.categoryId = categoryId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }
}

@Entity
@Table(name = "orders")
class Order extends BaseEntity {
    enum Status { PENDING_PAYMENT, PAID, FAILED, CANCELLED, PARTIALLY_REFUNDED, REFUNDED }

    @Column(name = "order_number") String orderNumber;
    @Column(name = "user_id") UUID userId;
    @Column(name = "idempotency_key") String idempotencyKey;
    @Enumerated(EnumType.STRING) Status status = Status.PENDING_PAYMENT;
    @Column(name = "subtotal_minor") long subtotalMinor;
    @Column(name = "discount_minor") long discountMinor;
    @Column(name = "tax_minor") long taxMinor;
    @Column(name = "total_minor") long totalMinor;
    @Column(name = "refunded_minor") long refundedMinor;
    String currency;
    @Column(name = "coupon_id") UUID couponId;
    @Column(name = "coupon_code") String couponCode;
    @Column(name = "payment_id") UUID paymentId;
    @Column(name = "paid_at") Instant paidAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    List<OrderItem> items = new ArrayList<>();

    protected Order() {}

    Order(String orderNumber, UUID userId, String idempotencyKey, String currency) {
        this.orderNumber = orderNumber;
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.currency = currency;
    }

    void applyRefund(long amount) {
        refundedMinor += amount;
        status = refundedMinor >= totalMinor ? Status.REFUNDED : Status.PARTIALLY_REFUNDED;
    }
}

@Entity
@Table(name = "order_items")
class OrderItem {
    @Id UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "order_id") Order order;
    @Column(name = "course_id") UUID courseId;
    @Column(name = "bundle_id") UUID bundleId;
    @Column(name = "instructor_id") UUID instructorId;
    String title;
    @Column(name = "list_price_minor") long listPriceMinor;
    @Column(name = "discount_minor") long discountMinor;
    @Column(name = "final_price_minor") long finalPriceMinor;
    @Column(name = "tax_minor") long taxMinor;
    boolean refunded;

    protected OrderItem() {}

    OrderItem(UUID id, Order order, UUID courseId, UUID bundleId, UUID instructorId, String title, long list, long discount, long fin, long tax) {
        this.id = id;
        this.order = order;
        this.courseId = courseId;
        this.bundleId = bundleId;
        this.instructorId = instructorId;
        this.title = title;
        this.listPriceMinor = list;
        this.discountMinor = discount;
        this.finalPriceMinor = fin;
        this.taxMinor = tax;
    }
}

@Entity
@Table(name = "coupon_redemptions")
class CouponRedemption {
    @Id UUID id;
    @Column(name = "coupon_id") UUID couponId;
    @Column(name = "user_id") UUID userId;
    @Column(name = "order_id") UUID orderId;
    @Column(name = "redeemed_at") Instant redeemedAt;

    protected CouponRedemption() {}

    CouponRedemption(UUID id, UUID couponId, UUID userId, UUID orderId) {
        this.id = id;
        this.couponId = couponId;
        this.userId = userId;
        this.orderId = orderId;
        this.redeemedAt = Instant.now();
    }
}

@Entity
@Table(name = "refunds")
class Refund extends BaseEntity {
    enum Status { REQUESTED, PROCESSING, PROCESSED, REJECTED, FAILED }

    @Column(name = "order_id") UUID orderId;
    @Column(name = "user_id") UUID userId;
    @Column(name = "amount_minor") long amountMinor;
    @JdbcTypeCode(SqlTypes.ARRAY) @Column(name = "item_ids", columnDefinition = "uuid[]") List<UUID> itemIds = new ArrayList<>();
    String reason;
    @Enumerated(EnumType.STRING) Status status = Status.REQUESTED;
    @Column(name = "provider_refund_id") String providerRefundId;
    @Column(name = "decided_by") UUID decidedBy;
    @Column(name = "decision_note") String decisionNote;
    @Column(name = "decided_at") Instant decidedAt;
    @Column(name = "processed_at") Instant processedAt;

    protected Refund() {}

    Refund(UUID orderId, UUID userId, long amount, List<UUID> itemIds, String reason) {
        this.orderId = orderId;
        this.userId = userId;
        this.amountMinor = amount;
        this.itemIds = new ArrayList<>(itemIds);
        this.reason = reason;
    }
}
