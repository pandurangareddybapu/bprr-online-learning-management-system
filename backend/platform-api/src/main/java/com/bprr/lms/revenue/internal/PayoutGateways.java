package com.bprr.lms.revenue.internal;

import com.bprr.lms.instructor.PayoutAccountRegistrar;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Configuration(proxyBeanMethods = false)
class PayoutGateways {

    @Bean
    PayoutGateway payoutGateway(Environment env, RestClient.Builder rest) {
        return switch (env.getProperty("lms.payments.provider", "sandbox")) {
            case "razorpay" -> new RazorpayXPayoutGateway(rest, env.getProperty("lms.payments.razorpay.base-url", "https://api.razorpay.com"),
                    env.getProperty("lms.payments.razorpay.key-id"), env.getProperty("lms.payments.razorpay.key-secret"),
                    env.getProperty("lms.payouts.razorpayx-account-number", ""));
            default -> new SandboxPayoutGateway();
        };
    }

    static String mask(PayoutAccountRegistrar.PayoutDetails d) {
        if ("UPI".equals(d.method())) {
            String[] p = d.upiId().split("@");
            return p[0].charAt(0) + "***@" + p[1];
        }
        String acc = d.accountNumber();
        return "XXXX" + acc.substring(Math.max(0, acc.length() - 4)) + " " + d.ifsc();
    }

    static final class SandboxPayoutGateway implements PayoutGateway {
        private final Map<String, ProviderPayout> payouts = new ConcurrentHashMap<>();

        @Override
        public PayoutAccountRegistrar.Registered register(String referenceId, String name, PayoutAccountRegistrar.PayoutDetails d) {
            return new PayoutAccountRegistrar.Registered("fa_sbx_" + UUID.randomUUID().toString().substring(0, 12), mask(d));
        }

        @Override
        public ProviderPayout create(String fundAccountRef, long amountMinor, String currency, String idempotencyKey, String narration) {
            return payouts.computeIfAbsent(idempotencyKey, k -> new ProviderPayout("pout_sbx_" + UUID.randomUUID().toString().substring(0, 12),
                    "processed", amountMinor, null));
        }

        @Override
        public ProviderPayout fetch(String providerRef) {
            return payouts.values().stream().filter(p -> p.id().equals(providerRef)).findFirst()
                    .orElse(new ProviderPayout(providerRef, "processed", 0, null));
        }
    }

    /** RazorpayX Payouts API: contacts -> fund accounts -> payouts (https://razorpay.com/docs/api/x/). */
    static final class RazorpayXPayoutGateway implements PayoutGateway {
        private final RestClient http;
        private final String accountNumber;

        RazorpayXPayoutGateway(RestClient.Builder b, String baseUrl, String keyId, String keySecret, String accountNumber) {
            String basic = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
            this.http = b.baseUrl(baseUrl).defaultHeader(HttpHeaders.AUTHORIZATION, "Basic " + basic).build();
            this.accountNumber = accountNumber;
        }

        @Override
        public PayoutAccountRegistrar.Registered register(String referenceId, String name, PayoutAccountRegistrar.PayoutDetails d) {
            JsonNode contact = http.post().uri("/v1/contacts").contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", name, "type", "vendor", "reference_id", referenceId)).retrieve().body(JsonNode.class);
            Map<String, Object> body = "UPI".equals(d.method())
                    ? Map.of("contact_id", contact.get("id").asString(), "account_type", "vpa", "vpa", Map.of("address", d.upiId()))
                    : Map.of("contact_id", contact.get("id").asString(), "account_type", "bank_account",
                    "bank_account", Map.of("name", d.accountHolderName(), "ifsc", d.ifsc(), "account_number", d.accountNumber()));
            JsonNode fa = http.post().uri("/v1/fund_accounts").contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
            return new PayoutAccountRegistrar.Registered(fa.get("id").asString(), mask(d));
        }

        @Override
        public ProviderPayout create(String fundAccountRef, long amountMinor, String currency, String idempotencyKey, String narration) {
            JsonNode r = http.post().uri("/v1/payouts").contentType(MediaType.APPLICATION_JSON).header("X-Payout-Idempotency", idempotencyKey)
                    .body(Map.of("account_number", accountNumber, "fund_account_id", fundAccountRef, "amount", amountMinor, "currency", currency,
                            "mode", "IMPS", "purpose", "payout", "queue_if_low_balance", true, "reference_id", idempotencyKey,
                            "narration", narration.length() > 30 ? narration.substring(0, 30) : narration))
                    .retrieve().body(JsonNode.class);
            return parse(r);
        }

        @Override
        public ProviderPayout fetch(String providerRef) {
            return parse(http.get().uri("/v1/payouts/{id}", providerRef).retrieve().body(JsonNode.class));
        }

        private static ProviderPayout parse(JsonNode r) {
            return new ProviderPayout(r.get("id").asString(), r.path("status").asString(), r.path("amount").asLong(),
                    r.path("status_details").path("description").asString(null));
        }
    }
}
