package com.bprr.lms.payment;

import java.util.UUID;

public record PaymentFailed(UUID paymentId, PaymentReference reference, UUID referenceId, UUID userId, String reason) {}
