package com.bprr.lms.shared.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers. All amounts are stored as long minor units (paise for INR) to avoid floating-point errors. */
public final class Money {
    private Money() {}

    /** Applies a percentage (may be fractional, e.g. 30.5) with HALF_UP rounding to the nearest minor unit. */
    public static long percentOf(long amountMinor, BigDecimal percent) {
        return BigDecimal.valueOf(amountMinor).multiply(percent)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Tax component contained in a tax-inclusive amount: amount * rate / (100 + rate). */
    public static long inclusiveTax(long grossMinor, BigDecimal ratePercent) {
        if (ratePercent.signum() == 0) return 0;
        return BigDecimal.valueOf(grossMinor).multiply(ratePercent)
                .divide(BigDecimal.valueOf(100).add(ratePercent), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Allocates {@code total} proportionally to {@code weights}; the rounding remainder goes to the largest weight. */
    public static long[] allocate(long total, long[] weights) {
        long sum = 0;
        for (long w : weights) sum += w;
        long[] out = new long[weights.length];
        if (sum == 0 || weights.length == 0) return out;
        long allocated = 0;
        int maxIdx = 0;
        for (int i = 0; i < weights.length; i++) {
            out[i] = BigDecimal.valueOf(total).multiply(BigDecimal.valueOf(weights[i]))
                    .divide(BigDecimal.valueOf(sum), 0, RoundingMode.DOWN).longValueExact();
            allocated += out[i];
            if (weights[i] > weights[maxIdx]) maxIdx = i;
        }
        out[maxIdx] += total - allocated;
        return out;
    }
}
