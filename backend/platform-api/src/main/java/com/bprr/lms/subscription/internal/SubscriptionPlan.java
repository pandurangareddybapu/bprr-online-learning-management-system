package com.bprr.lms.subscription.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.ZoneOffset;

@Entity
@Table(name = "subscription_plans")
class SubscriptionPlan extends BaseEntity {
    enum Period { MONTHLY, ANNUAL }

    private String code;
    private String name;
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(name = "billing_period")
    private Period billingPeriod;
    @Column(name = "price_minor")
    private long priceMinor;
    private String currency = "INR";
    private int tier;
    private boolean active = true;

    protected SubscriptionPlan() {}

    SubscriptionPlan(String code, String name, String description, Period period, long priceMinor, int tier) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.billingPeriod = period;
        this.priceMinor = priceMinor;
        this.tier = tier;
    }

    void update(String name, String description, Long priceMinor, Boolean active) {
        if (name != null) this.name = name;
        if (description != null) this.description = description;
        if (priceMinor != null) this.priceMinor = priceMinor;
        if (active != null) this.active = active;
    }

    Instant periodEndFrom(Instant start) {
        var z = start.atOffset(ZoneOffset.UTC);
        return (billingPeriod == Period.MONTHLY ? z.plusMonths(1) : z.plusYears(1)).toInstant();
    }

    String getCode() { return code; }
    String getName() { return name; }
    String getDescription() { return description; }
    Period getBillingPeriod() { return billingPeriod; }
    long getPriceMinor() { return priceMinor; }
    String getCurrency() { return currency; }
    int getTier() { return tier; }
    boolean isActive() { return active; }
}
