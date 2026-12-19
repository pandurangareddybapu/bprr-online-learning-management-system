package com.bprr.lms.commerce.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface CartRepository extends JpaRepository<Cart, UUID> {
    Optional<Cart> findByUserId(UUID userId);
}

interface BundleRepository extends JpaRepository<Bundle, UUID> {
    Optional<Bundle> findBySlug(String slug);

    List<Bundle> findByActiveTrueOrderByTitleAsc();
}

interface CouponRepository extends JpaRepository<Coupon, UUID> {
    @Query("select c from Coupon c where upper(c.code) = upper(:code)")
    Optional<Coupon> findByCode(@Param("code") String code);

    List<Coupon> findByInstructorIdOrderByCreatedAtDesc(UUID instructorId);

    /** Atomic, limit-respecting redemption counter. */
    @Modifying
    @Query("update Coupon c set c.redemptionsCount = c.redemptionsCount + 1 where c.id = :id and (c.maxRedemptions is null or c.redemptionsCount < c.maxRedemptions)")
    int incrementRedemptions(@Param("id") UUID id);
}

interface PromotionRepository extends JpaRepository<Promotion, UUID> {
    @Query("select p from Promotion p where p.active = true and p.startsAt <= :now and p.endsAt > :now")
    List<Promotion> activeAt(@Param("now") Instant now);
}

interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByUserIdAndIdempotencyKey(UUID userId, String key);

    Page<Order> findByUserId(UUID userId, Pageable pageable);

    Page<Order> findByStatus(Order.Status status, Pageable pageable);
}

interface CouponRedemptionRepository extends JpaRepository<CouponRedemption, UUID> {
    long countByCouponIdAndUserId(UUID couponId, UUID userId);

    boolean existsByOrderId(UUID orderId);
}

interface RefundRepository extends JpaRepository<Refund, UUID> {
    List<Refund> findByOrderId(UUID orderId);

    Page<Refund> findByStatus(Refund.Status status, Pageable pageable);
}
