package com.bprr.lms.payment;

import java.time.Instant;
import java.util.UUID;

public record PaymentInfo(UUID id, PaymentReference reference, UUID referenceId, UUID userId, String provider, String providerOrderId,
                          String providerPaymentId, long amountMinor, long refundedMinor, String currency, String status, Instant capturedAt) {}
