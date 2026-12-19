package com.bprr.lms.payment.internal;

import com.bprr.lms.payment.*;
import com.bprr.lms.payment.internal.gateway.PaymentGateway;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.domain.Ids;
import com.bprr.lms.shared.error.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
class PaymentService implements PaymentApi {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private final PaymentRepository payments;
    private final WebhookEventRepository webhooks;
    private final PaymentGateway gateway;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final MeterRegistry meters;
    private final Duration pendingTimeout;

    PaymentService(PaymentRepository payments, WebhookEventRepository webhooks, PaymentGateway gateway, ApplicationEventPublisher events,
                   Auditor auditor, MeterRegistry meters, @Value("${lms.payments.pending-order-timeout}") Duration pendingTimeout) {
        this.payments = payments;
        this.webhooks = webhooks;
        this.gateway = gateway;
        this.events = events;
        this.auditor = auditor;
        this.meters = meters;
        this.pendingTimeout = pendingTimeout;
    }

    static PaymentInfo info(Payment p) {
        return new PaymentInfo(p.getId(), p.getReferenceType(), p.getReferenceId(), p.getUserId(), p.getProvider(), p.getProviderOrderId(),
                p.getProviderPaymentId(), p.getAmountMinor(), p.getRefundedMinor(), p.getCurrency(), p.getStatus().name(), p.getCapturedAt());
    }

    @Override
    public CheckoutSession createPayment(PaymentReference reference, UUID referenceId, UUID userId, long amountMinor, String currency, String receipt) {
        if (amountMinor <= 0) throw ApiException.badRequest("invalid_amount", "Amount must be positive");
        String orderId = gateway.createOrder(amountMinor, currency, receipt,
                Map.of("reference_type", reference.name(), "reference_id", referenceId.toString()));
        Payment p = payments.save(new Payment(reference, referenceId, userId, gateway.name(), orderId, amountMinor, currency));
        meters.counter("lms.payments.created", "reference", reference.name()).increment();
        return new CheckoutSession(p.getId(), gateway.name(), orderId, gateway.publicKey(), amountMinor, currency);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PaymentInfo> find(UUID paymentId) {
        return payments.findById(paymentId).map(PaymentService::info);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutSession checkoutSession(UUID paymentId) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment", paymentId));
        return new CheckoutSession(p.getId(), p.getProvider(), p.getProviderOrderId(), gateway.publicKey(), p.getAmountMinor(), p.getCurrency());
    }

    /** Client-side callback after hosted checkout. Signature proves the provider authorised this payment for this order. */
    PaymentInfo confirm(UUID paymentId, UUID userId, String providerPaymentId, String signature) {
        Payment p = payments.findById(paymentId).filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> ApiException.notFound("Payment", paymentId));
        if (!gateway.verifyPaymentSignature(p.getProviderOrderId(), providerPaymentId, signature)) {
            meters.counter("lms.payments.signature_invalid").increment();
            auditor.record("payment.signature_invalid", "payment", paymentId, providerPaymentId);
            throw ApiException.badRequest("invalid_signature", "Payment signature verification failed");
        }
        markCaptured(p, providerPaymentId, null);
        return info(p);
    }

    private void markCaptured(Payment p, String providerPaymentId, String method) {
        if (p.capture(providerPaymentId, method)) {
            meters.counter("lms.payments.captured", "reference", p.getReferenceType().name()).increment();
            auditor.record("payment.captured", "payment", p.getId(), providerPaymentId);
            events.publishEvent(new PaymentCaptured(p.getId(), p.getReferenceType(), p.getReferenceId(), p.getUserId(), p.getAmountMinor(), p.getCurrency()));
        }
    }

    private void markFailed(Payment p, String providerPaymentId, String reason) {
        if (p.fail(providerPaymentId, reason)) {
            meters.counter("lms.payments.failed", "reference", p.getReferenceType().name()).increment();
            events.publishEvent(new PaymentFailed(p.getId(), p.getReferenceType(), p.getReferenceId(), p.getUserId(), reason));
        }
    }

    /** Verified, de-duplicated webhook processing. Unknown event types are stored and acknowledged. */
    boolean handleWebhook(String provider, String rawBody, String signature, String eventIdHeader) {
        if (!provider.equals(gateway.name())) throw ApiException.notFound("Webhook provider", provider);
        if (!gateway.verifyWebhookSignature(rawBody, signature)) {
            meters.counter("lms.webhooks.rejected").increment();
            log.warn("Rejected {} webhook with invalid signature", provider);
            return false;
        }
        PaymentGateway.WebhookEvent ev = gateway.parseWebhook(rawBody, eventIdHeader);
        if (webhooks.existsByProviderAndEventId(provider, ev.eventId())) {
            meters.counter("lms.webhooks.duplicate").increment();
            return true;
        }
        WebhookEventRecord rec = webhooks.save(new WebhookEventRecord(Ids.newId(), provider, ev.eventId(), ev.type(), rawBody));
        switch (ev.type()) {
            case "payment.captured", "order.paid" -> paymentByOrder(ev).ifPresentOrElse(
                    p -> { markCaptured(p, ev.payment().id(), ev.payment().method()); rec.processed(); }, () -> rec.ignored("unknown order"));
            case "payment.failed" -> paymentByOrder(ev).ifPresentOrElse(
                    p -> { markFailed(p, ev.payment().id(), ev.payment().errorDescription()); rec.processed(); }, () -> rec.ignored("unknown order"));
            case "refund.processed", "refund.failed" -> {
                var r = ev.refund();
                payments.findByProviderPaymentId(r.paymentId()).ifPresentOrElse(p -> {
                    String rr = r.notes() == null ? null : r.notes().get("refund_request_id");
                    settleRefund(p, rr == null ? null : UUID.fromString(rr), r.id(), r.amountMinor(), r.processed(), r.processed() ? null : "provider reported failure");
                    rec.processed();
                }, () -> rec.ignored("unknown payment"));
            }
            default -> rec.ignored("unhandled event type");
        }
        meters.counter("lms.webhooks.processed", "type", ev.type()).increment();
        return true;
    }

    private Optional<Payment> paymentByOrder(PaymentGateway.WebhookEvent ev) {
        return ev.payment() == null ? Optional.empty() : payments.findByProviderOrderId(ev.payment().orderId());
    }

    @Override
    public String refund(UUID paymentId, long amountMinor, String reason, UUID refundRequestId) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment", paymentId));
        if (p.getStatus() != Payment.Status.CAPTURED && p.getStatus() != Payment.Status.PARTIALLY_REFUNDED)
            throw ApiException.rule("not_refundable", "Payment is not in a refundable state");
        if (amountMinor <= 0 || p.getRefundedMinor() + amountMinor > p.getAmountMinor())
            throw ApiException.rule("refund_exceeds_payment", "Refund exceeds the refundable amount");
        var r = gateway.refund(p.getProviderPaymentId(), amountMinor, Map.of("refund_request_id", refundRequestId.toString(), "reason", reason));
        auditor.record("payment.refund_requested", "payment", paymentId, r.id() + " " + amountMinor);
        if (r.processed() || r.failed()) settleRefund(p, refundRequestId, r.id(), amountMinor, r.processed(), r.failed() ? "provider reported failure" : null);
        return r.id();
    }

    private void settleRefund(Payment p, UUID refundRequestId, String providerRefundId, long amount, boolean ok, String reason) {
        String key = "settled:" + providerRefundId;
        if (webhooks.existsByProviderAndEventId(p.getProvider(), key)) return; // already settled via another path
        WebhookEventRecord marker = new WebhookEventRecord(Ids.newId(), p.getProvider(), key, ok ? "refund.settled" : "refund.failed", "{}");
        marker.processed();
        webhooks.save(marker);
        if (ok) p.refunded(amount);
        events.publishEvent(new RefundSettled(p.getId(), refundRequestId, providerRefundId, amount, ok, reason));
    }

    @Override
    public void reconcile(UUID paymentId) {
        payments.findById(paymentId).filter(p -> p.getStatus() == Payment.Status.CREATED).ifPresent(p -> {
            var list = gateway.fetchOrderPayments(p.getProviderOrderId());
            var captured = list.stream().filter(PaymentGateway.ProviderPayment::captured).findFirst();
            if (captured.isPresent()) {
                markCaptured(p, captured.get().id(), captured.get().method());
            } else if (p.getCreatedAt().plus(pendingTimeout).isBefore(Instant.now())) {
                markFailed(p, null, list.isEmpty() ? "Checkout abandoned" : "Payment failed");
            }
        });
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT2M")
    void reconcilePending() {
        for (Payment p : payments.findTop100ByStatusAndCreatedAtBefore(Payment.Status.CREATED, Instant.now().minus(Duration.ofMinutes(10)))) {
            try {
                reconcile(p.getId());
            } catch (RuntimeException e) {
                log.warn("Reconciliation failed for payment {}: {}", p.getId(), e.getMessage());
            }
        }
    }

    Payment owned(UUID paymentId, UUID userId) {
        return payments.findById(paymentId).filter(p -> p.getUserId().equals(userId)).orElseThrow(() -> ApiException.notFound("Payment", paymentId));
    }
}
