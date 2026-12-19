package com.bprr.lms.payment;

import java.util.UUID;

public record PaymentCaptured(UUID paymentId, PaymentReference reference, UUID referenceId, UUID userId, long amountMinor, String currency) {}
