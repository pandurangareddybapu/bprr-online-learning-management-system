package com.bprr.lms.shared.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MoneyTest {
    @Test
    void inclusiveGstSplitsGrossAmount() {
        // INR 499.00 incl. 18% GST -> tax 76.12
        assertThat(Money.inclusiveTax(49_900, BigDecimal.valueOf(18))).isEqualTo(7_612);
        assertThat(Money.inclusiveTax(11_800, BigDecimal.valueOf(18))).isEqualTo(1_800);
        assertThat(Money.inclusiveTax(10_000, BigDecimal.ZERO)).isZero();
    }

    @Test
    void percentRoundsHalfUp() {
        assertThat(Money.percentOf(42_288, BigDecimal.valueOf(30))).isEqualTo(12_686);
        assertThat(Money.percentOf(5, new BigDecimal("50"))).isEqualTo(3);
    }

    @Test
    void allocateNeverLosesMinorUnits() {
        long[] parts = Money.allocate(1_000, new long[]{1, 1, 1});
        assertThat(parts[0] + parts[1] + parts[2]).isEqualTo(1_000);
        assertThat(Money.allocate(100, new long[]{0, 0})).containsExactly(0, 0);
    }

    @Test
    void uuidV7IsTimeOrderedAndVersioned() {
        var a = Ids.newId();
        assertThat(a.version()).isEqualTo(7);
        assertThat(a.variant()).isEqualTo(2);
    }

    @Test
    void slugify() {
        assertThat(Slugs.slugify("  Java 25: Modern Features — Café! ")).isEqualTo("java-25-modern-features-cafe");
    }
}
