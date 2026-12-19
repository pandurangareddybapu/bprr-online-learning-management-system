package com.bprr.lms.revenue.internal;

import com.bprr.lms.instructor.PayoutAccountRegistrar;

/** Port to a payout provider (e.g. RazorpayX). Bank/UPI details are tokenized at the provider. */
interface PayoutGateway {
    PayoutAccountRegistrar.Registered register(String referenceId, String displayName, PayoutAccountRegistrar.PayoutDetails details);

    ProviderPayout create(String fundAccountRef, long amountMinor, String currency, String idempotencyKey, String narration);

    ProviderPayout fetch(String providerRef);

    record ProviderPayout(String id, String status, long amountMinor, String failureReason) {
        boolean paid() { return "processed".equals(status); }
        boolean failed() { return "failed".equals(status) || "reversed".equals(status) || "rejected".equals(status) || "cancelled".equals(status); }
    }
}
