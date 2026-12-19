package com.bprr.lms.payment.internal.gateway;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Razorpay Orders/Payments/Refunds REST integration (https://razorpay.com/docs/api/). */
public class RazorpayGateway implements PaymentGateway {
    private final RestClient http;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final ObjectMapper json;

    public RazorpayGateway(RestClient.Builder builder, String baseUrl, String keyId, String keySecret, String webhookSecret, ObjectMapper json) {
        if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank() || webhookSecret == null || webhookSecret.isBlank())
            throw new IllegalStateException("Razorpay key id, key secret and webhook secret must be configured");
        String basic = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
        this.http = builder.baseUrl(baseUrl).defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basic).build();
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
        this.json = json;
    }

    @Override public String name() { return "razorpay"; }
    @Override public String publicKey() { return keyId; }

    @Override
    public String createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes) {
        JsonNode r = http.post().uri("/v1/orders").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountMinor, "currency", currency, "receipt", receipt, "notes", notes))
                .retrieve().body(JsonNode.class);
        return r.get("id").asString();
    }

    @Override
    public boolean verifyPaymentSignature(String orderId, String paymentId, String signature) {
        return Hmac.matches(Hmac.sha256Hex(keySecret, orderId + "|" + paymentId), signature);
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        return Hmac.matches(Hmac.sha256Hex(webhookSecret, rawBody), signature);
    }

    @Override
    public WebhookEvent parseWebhook(String rawBody, String eventIdHeader) {
        JsonNode root = json.readTree(rawBody);
        String type = root.path("event").asString();
        JsonNode p = root.path("payload").path("payment").path("entity");
        JsonNode r = root.path("payload").path("refund").path("entity");
        ProviderPayment payment = p.isMissingNode() ? null : payment(p);
        ProviderRefund refund = r.isMissingNode() ? null : refund(r);
        String eventId = eventIdHeader != null ? eventIdHeader : type + ":" + (refund != null ? refund.id() : payment != null ? payment.id() : root.path("created_at").asString());
        return new WebhookEvent(eventId, type, payment, refund);
    }

    @Override
    public ProviderRefund refund(String paymentId, long amountMinor, Map<String, String> notes) {
        JsonNode r = http.post().uri("/v1/payments/{id}/refund", paymentId).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("amount", amountMinor, "notes", notes)).retrieve().body(JsonNode.class);
        return refund(r);
    }

    @Override
    public List<ProviderPayment> fetchOrderPayments(String orderId) {
        JsonNode r = http.get().uri("/v1/orders/{id}/payments", orderId).retrieve().body(JsonNode.class);
        List<ProviderPayment> out = new ArrayList<>();
        r.path("items").forEach(n -> out.add(payment(n)));
        return out;
    }

    private static ProviderPayment payment(JsonNode n) {
        return new ProviderPayment(n.path("id").asString(), n.path("order_id").asString(), n.path("amount").asLong(), n.path("status").asString(),
                n.path("method").asString(null), n.path("error_description").asString(null));
    }

    private static ProviderRefund refund(JsonNode n) {
        Map<String, String> notes = new HashMap<>();
        n.path("notes").properties().forEach(e -> notes.put(e.getKey(), e.getValue().asString()));
        return new ProviderRefund(n.path("id").asString(), n.path("payment_id").asString(), n.path("amount").asLong(), n.path("status").asString(), notes);
    }
}
