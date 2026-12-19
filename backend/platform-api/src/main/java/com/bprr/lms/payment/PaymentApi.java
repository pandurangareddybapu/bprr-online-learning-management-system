package com.bprr.lms.payment;

import java.util.Optional;
import java.util.UUID;

public interface PaymentApi {
    /** Creates a provider order for hosted/tokenized collection. The platform never handles raw card data. */
    CheckoutSession createPayment(PaymentReference reference, UUID referenceId, UUID userId, long amountMinor, String currency, String receipt);

    Optional<PaymentInfo> find(UUID paymentId);

    /** Rebuilds the client checkout data for a still-pending payment (idempotent checkout retries). */
    CheckoutSession checkoutSession(UUID paymentId);

    /**
     * Requests a refund at the provider. Completion is signalled by {@link RefundSettled} (synchronously for providers
     * that settle immediately, otherwise via webhook).
     */
    String refund(UUID paymentId, long amountMinor, String reason, UUID refundRequestId);

    /** Re-checks a pending payment with the provider (reconciliation for lost webhooks/callbacks). */
    void reconcile(UUID paymentId);
}
