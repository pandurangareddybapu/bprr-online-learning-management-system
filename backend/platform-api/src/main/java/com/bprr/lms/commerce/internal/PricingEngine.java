package com.bprr.lms.commerce.internal;

import com.bprr.lms.shared.domain.Money;

import java.math.BigDecimal;
import java.util.*;

/**
 * Pure pricing function (no I/O): list price -> best active promotion -> coupon -> tax-inclusive GST split.
 * Bundles are priced as a unit and settled per course in proportion to course list prices.
 */
final class PricingEngine {
    record CourseItem(UUID courseId, UUID instructorId, UUID categoryId, String title, long listPriceMinor) {}

    record BundleItem(UUID bundleId, String title, long priceMinor, List<CourseItem> courses) {}

    record PromotionRule(String name, int percent, UUID categoryId) {}

    record CouponRule(UUID id, String code, boolean percent, long value, UUID courseId, UUID instructorId, long minOrderMinor) {}

    /** One settlement line per course (bundles are expanded). */
    record Line(UUID courseId, UUID bundleId, UUID instructorId, String title, long listPriceMinor, long promoDiscountMinor,
                long couponDiscountMinor, long finalPriceMinor, long taxMinor, String promotion) {
        long discountMinor() { return promoDiscountMinor + couponDiscountMinor; }
    }

    record Quote(List<Line> lines, long subtotalMinor, long discountMinor, long taxMinor, long totalMinor, String couponCode,
                 String couponError) {}

    private PricingEngine() {}

    static Quote price(List<CourseItem> courses, List<BundleItem> bundles, List<PromotionRule> promotions, CouponRule coupon, BigDecimal gstRate) {
        List<Line> lines = new ArrayList<>();
        for (CourseItem c : courses) {
            PromotionRule best = promotions.stream().filter(p -> p.categoryId() == null || p.categoryId().equals(c.categoryId()))
                    .max(Comparator.comparingInt(PromotionRule::percent)).orElse(null);
            long promo = best == null ? 0 : Money.percentOf(c.listPriceMinor(), BigDecimal.valueOf(best.percent()));
            lines.add(new Line(c.courseId(), null, c.instructorId(), c.title(), c.listPriceMinor(), promo, 0, c.listPriceMinor() - promo, 0,
                    best == null ? null : best.name()));
        }
        for (BundleItem b : bundles) {
            long[] weights = b.courses().stream().mapToLong(CourseItem::listPriceMinor).toArray();
            if (Arrays.stream(weights).sum() == 0) Arrays.fill(weights, 1);
            long[] shares = Money.allocate(b.priceMinor(), weights);
            for (int i = 0; i < b.courses().size(); i++) {
                CourseItem c = b.courses().get(i);
                lines.add(new Line(c.courseId(), b.bundleId(), c.instructorId(), b.title() + " - " + c.title(), shares[i], 0, 0, shares[i], 0, null));
            }
        }

        String couponError = null;
        if (coupon != null) {
            long afterPromo = lines.stream().mapToLong(Line::finalPriceMinor).sum();
            List<Integer> eligible = new ArrayList<>();
            for (int i = 0; i < lines.size(); i++) {
                Line l = lines.get(i);
                boolean scopeOk = (coupon.courseId() == null || coupon.courseId().equals(l.courseId()))
                        && (coupon.instructorId() == null || coupon.instructorId().equals(l.instructorId()));
                if (scopeOk && l.bundleId() == null && l.finalPriceMinor() > 0) eligible.add(i);
            }
            if (afterPromo < coupon.minOrderMinor()) couponError = "Order total is below the coupon minimum";
            else if (eligible.isEmpty()) couponError = "Coupon does not apply to these items";
            else {
                long[] discounts = new long[eligible.size()];
                if (coupon.percent()) {
                    for (int k = 0; k < eligible.size(); k++)
                        discounts[k] = Money.percentOf(lines.get(eligible.get(k)).finalPriceMinor(), BigDecimal.valueOf(coupon.value()));
                } else {
                    long[] weights = eligible.stream().mapToLong(i -> lines.get(i).finalPriceMinor()).toArray();
                    long total = Math.min(coupon.value(), Arrays.stream(weights).sum());
                    discounts = Money.allocate(total, weights);
                }
                for (int k = 0; k < eligible.size(); k++) {
                    int i = eligible.get(k);
                    Line l = lines.get(i);
                    long d = Math.min(discounts[k], l.finalPriceMinor());
                    lines.set(i, new Line(l.courseId(), l.bundleId(), l.instructorId(), l.title(), l.listPriceMinor(), l.promoDiscountMinor(), d,
                            l.finalPriceMinor() - d, 0, l.promotion()));
                }
            }
        }

        List<Line> taxed = lines.stream().map(l -> new Line(l.courseId(), l.bundleId(), l.instructorId(), l.title(), l.listPriceMinor(),
                l.promoDiscountMinor(), l.couponDiscountMinor(), l.finalPriceMinor(), Money.inclusiveTax(l.finalPriceMinor(), gstRate), l.promotion())).toList();
        long subtotal = taxed.stream().mapToLong(Line::listPriceMinor).sum();
        long discount = taxed.stream().mapToLong(Line::discountMinor).sum();
        long tax = taxed.stream().mapToLong(Line::taxMinor).sum();
        long total = taxed.stream().mapToLong(Line::finalPriceMinor).sum();
        // Bundle discount relative to separate prices is shown as part of the subtotal (bundle price is the list price).
        return new Quote(taxed, subtotal, discount, tax, total, coupon == null || couponError != null ? null : coupon.code(), couponError);
    }
}
