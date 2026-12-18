package com.bprr.lms.payment.internal.gateway;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deterministic provider double used for local development, demos and automated tests. It follows the Razorpay
 * signature scheme so the same verification code paths are exercised. Never enable in production.
 */
public class SandboxGateway implements PaymentGateway {
    private final String secret;
    private final ObjectMapper json;
    private final Map<String, List<ProviderPayment>> paymentsByOrder = new ConcurrentHashMap<>();

    public SandboxGateway(String secret, ObjectMapper json) {
        this.secret = secret;
        this.json = json;
    }

    @Override public String name() { return "sandbox"; }
    @Override public String publicKey() { return "sandbox_key"; }

    @Override
    public String createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes) {
        return "order_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 18);
    }

    /** Simulates the customer completing (or failing) payment in the hosted checkout. */
    public ProviderPayment simulatePayment(String orderId, long amountMinor, boolean success) {
        String id = "pay_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 18);
        ProviderPayment p = new ProviderPayment(id, orderId, amountMinor, success ? "captured" : "failed", "upi", success ? null : "Payment declined by bank");
        paymentsByOrder.computeIfAbsent(orderId, k -> new ArrayList<>()).add(p);
        return p;
    }

    public String sign(String orderId, String paymentId) {
        return Hmac.sha256Hex(secret, orderId + "|" + paymentId);
    }

    public String signWebhook(String body) {
        return Hmac.sha256Hex(secret, body);
    }

    @Override
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        return Hmac.matches(sign(orderId, paymentId), signature);
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        return Hmac.matches(signWebhook(rawBody), signature);
    }

    @Override
    public WebhookEvent parseWebhook(String rawBody, String eventIdHeader) {
        JsonNode root = json.readTree(rawBody);
        JsonNode p = root.path("payment");
        ProviderPayment payment = p.isMissingNode() ? null : new ProviderPayment(p.path("id").asString(), p.path("order_id").asString(),
                p.path("amount").asLong(), p.path("status").asString(), "upi", p.path("error_description").asString(null));
        return new WebhookEvent(root.path("id").asString(eventIdHeader), root.path("event").asString(), payment, null);
    }

    @Override
    public ProviderRefund refund(String providerPaymentId, long amountMinor, Map<String, String> notes) {
        return new ProviderRefund("rfnd_sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16), providerPaymentId, amountMinor,
                "processed", notes);
    }

    @Override
    public List<ProviderPayment> fetchOrderPayments(String orderId) {
        return List.copyOf(paymentsByOrder.getOrDefault(orderId, List.of()));
    }
}
