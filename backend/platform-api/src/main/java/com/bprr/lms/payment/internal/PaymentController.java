package com.bprr.lms.payment.internal;

import com.bprr.lms.payment.PaymentInfo;
import com.bprr.lms.payment.internal.gateway.PaymentGateway;
import com.bprr.lms.payment.internal.gateway.SandboxGateway;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

@RestController
@Tag(name = "Payments")
class PaymentController {
    private final PaymentService payments;
    private final PaymentGateway gateway;
    private final ObjectMapper json;

    PaymentController(PaymentService payments, PaymentGateway gateway, ObjectMapper json) {
        this.payments = payments;
        this.gateway = gateway;
        this.json = json;
    }

    record ConfirmRequest(@NotBlank @Size(max = 100) String providerPaymentId, @NotBlank @Size(max = 200) String signature) {}

    record SimulateRequest(boolean success) {}

    record SimulatedPayment(String providerPaymentId, String signature, String status) {}

    @GetMapping("/api/v1/payments/{paymentId}")
    PaymentInfo get(@PathVariable UUID paymentId, @AuthenticationPrincipal AuthenticatedUser user) {
        return PaymentService.info(payments.owned(paymentId, user.id()));
    }

    @PostMapping("/api/v1/payments/{paymentId}/confirm")
    PaymentInfo confirm(@PathVariable UUID paymentId, @Valid @RequestBody ConfirmRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        return payments.confirm(paymentId, user.id(), req.providerPaymentId(), req.signature());
    }

    /** Provider webhooks. The raw body is required for signature verification. */
    @PostMapping("/api/v1/payments/webhooks/{provider}")
    ResponseEntity<Void> webhook(@PathVariable String provider, @RequestBody String body,
                                 @RequestHeader(value = "X-Razorpay-Signature", required = false) String razorpaySig,
                                 @RequestHeader(value = "X-Sandbox-Signature", required = false) String sandboxSig,
                                 @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        if (body.length() > 1_000_000) return ResponseEntity.status(413).build();
        String sig = razorpaySig != null ? razorpaySig : sandboxSig;
        return payments.handleWebhook(provider, body, sig, eventId) ? ResponseEntity.ok().build() : ResponseEntity.badRequest().build();
    }

    /**
     * Sandbox only: simulates the customer paying in the provider's hosted checkout. On success returns the values the
     * real checkout widget would hand back to the client; on failure delivers a signed payment.failed webhook.
     */
    @PostMapping("/api/v1/payments/sandbox/{paymentId}/simulate")
    SimulatedPayment simulate(@PathVariable UUID paymentId, @RequestBody SimulateRequest req, @AuthenticationPrincipal AuthenticatedUser user) {
        if (!(gateway instanceof SandboxGateway sandbox)) throw ApiException.notFound("Endpoint", "sandbox");
        Payment p = payments.owned(paymentId, user.id());
        var sp = sandbox.simulatePayment(p.getProviderOrderId(), p.getAmountMinor(), req.success());
        if (!req.success()) {
            String body = json.writeValueAsString(Map.of("id", "evt_" + UUID.randomUUID(), "event", "payment.failed",
                    "payment", Map.of("id", sp.id(), "order_id", sp.orderId(), "amount", sp.amountMinor(), "status", "failed",
                            "error_description", sp.errorDescription())));
            payments.handleWebhook("sandbox", body, sandbox.signWebhook(body), null);
            return new SimulatedPayment(sp.id(), null, "failed");
        }
        return new SimulatedPayment(sp.id(), sandbox.sign(sp.orderId(), sp.id()), "captured");
    }
}
