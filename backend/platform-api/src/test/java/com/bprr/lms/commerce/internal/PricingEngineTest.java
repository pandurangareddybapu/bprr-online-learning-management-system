package com.bprr.lms.commerce.internal;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PricingEngineTest {
    static final BigDecimal GST = BigDecimal.valueOf(18);
    final UUID cat = UUID.randomUUID(), instr = UUID.randomUUID(), other = UUID.randomUUID();
    final PricingEngine.CourseItem a = new PricingEngine.CourseItem(UUID.randomUUID(), instr, cat, "A", 100_000);
    final PricingEngine.CourseItem b = new PricingEngine.CourseItem(UUID.randomUUID(), other, UUID.randomUUID(), "B", 50_000);

    @Test
    void listPricesWithInclusiveTax() {
        var q = PricingEngine.price(List.of(a, b), List.of(), List.of(), null, GST);
        assertThat(q.totalMinor()).isEqualTo(150_000);
        assertThat(q.discountMinor()).isZero();
        assertThat(q.taxMinor()).isEqualTo(15_254 + 7_627);
    }

    @Test
    void bestPromotionForCategoryApplies() {
        var promos = List.of(new PricingEngine.PromotionRule("site", 10, null), new PricingEngine.PromotionRule("cat", 40, cat));
        var q = PricingEngine.price(List.of(a, b), List.of(), promos, null, GST);
        assertThat(q.lines().get(0).finalPriceMinor()).isEqualTo(60_000);
        assertThat(q.lines().get(1).finalPriceMinor()).isEqualTo(45_000);
    }

    @Test
    void instructorScopedPercentCouponOnlyHitsTheirCourses() {
        var coupon = new PricingEngine.CouponRule(UUID.randomUUID(), "TEACH50", true, 50, null, instr, 0);
        var q = PricingEngine.price(List.of(a, b), List.of(), List.of(), coupon, GST);
        assertThat(q.lines().get(0).finalPriceMinor()).isEqualTo(50_000);
        assertThat(q.lines().get(1).finalPriceMinor()).isEqualTo(50_000);
        assertThat(q.couponCode()).isEqualTo("TEACH50");
    }

    @Test
    void fixedCouponIsSpreadAndCappedAtTotal() {
        var coupon = new PricingEngine.CouponRule(UUID.randomUUID(), "BIG", false, 1_000_000, null, null, 0);
        var q = PricingEngine.price(List.of(a, b), List.of(), List.of(), coupon, GST);
        assertThat(q.totalMinor()).isZero();
        assertThat(q.taxMinor()).isZero();
    }

    @Test
    void couponMinimumIsEnforced() {
        var coupon = new PricingEngine.CouponRule(UUID.randomUUID(), "MIN", true, 10, null, null, 1_000_000);
        var q = PricingEngine.price(List.of(a), List.of(), List.of(), coupon, GST);
        assertThat(q.couponError()).isNotNull();
        assertThat(q.totalMinor()).isEqualTo(100_000);
    }

    @Test
    void bundlePriceIsSettledProportionallyPerCourse() {
        var bundle = new PricingEngine.BundleItem(UUID.randomUUID(), "Bundle", 90_000, List.of(a, b));
        var q = PricingEngine.price(List.of(), List.of(bundle), List.of(), null, GST);
        assertThat(q.lines()).hasSize(2);
        assertThat(q.totalMinor()).isEqualTo(90_000);
        assertThat(q.lines().get(0).finalPriceMinor()).isEqualTo(60_000);
        assertThat(q.lines().get(1).finalPriceMinor()).isEqualTo(30_000);
    }
}
