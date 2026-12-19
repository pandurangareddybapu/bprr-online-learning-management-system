package com.bprr.lms.payment.internal;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByProviderOrderId(String providerOrderId);

    Optional<Payment> findByProviderPaymentId(String providerPaymentId);

    List<Payment> findTop100ByStatusAndCreatedAtBefore(Payment.Status status, Instant before);
}

interface WebhookEventRepository extends JpaRepository<WebhookEventRecord, UUID> {
    boolean existsByProviderAndEventId(String provider, String eventId);
}
