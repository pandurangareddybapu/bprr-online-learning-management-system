package com.bprr.lms.payment.internal.gateway;

import java.util.List;
import java.util.Map;

/** Port to a payment provider. Implementations must be stateless and thread-safe. */
public interface PaymentGateway {
    String name();

    String publicKey();

    String createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes);

    boolean verifyPaymentSignature(String providerOrderId, String providerPaymentId, String signature);

    boolean verifyWebhookSignature(String rawBody, String signature);

    WebhookEvent parseWebhook(String rawBody, String eventIdHeader);

    ProviderRefund refund(String providerPaymentId, long amountMinor, Map<String, String> notes);

    List<ProviderPayment> fetchOrderPayments(String providerOrderId);

    record ProviderPayment(String id, String orderId, long amountMinor, String status, String method, String errorDescription) {
        public boolean captured() { return "captured".equals(status); }
        public boolean failed() { return "failed".equals(status); }
    }

    record ProviderRefund(String id, String paymentId, long amountMinor, String status, Map<String, String> notes) {
        public boolean processed() { return "processed".equals(status); }
        public boolean failed() { return "failed".equals(status); }
    }

    record WebhookEvent(String eventId, String type, ProviderPayment payment, ProviderRefund refund) {}
}
