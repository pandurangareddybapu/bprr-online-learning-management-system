package com.bprr.lms.payment;

import java.util.UUID;

/** Data the client needs to open the provider's hosted checkout (e.g. Razorpay Checkout). */
public record CheckoutSession(UUID paymentId, String provider, String providerOrderId, String publicKey, long amountMinor, String currency) {}
