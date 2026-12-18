package com.bprr.lms.subscription.internal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

interface PlanRepository extends JpaRepository<SubscriptionPlan, UUID> {
    Optional<SubscriptionPlan> findByCode(String code);

    List<SubscriptionPlan> findByActiveTrueOrderByPriceMinorAsc();
}

interface EntitlementRuleRepository extends JpaRepository<EntitlementRule, UUID> {
    List<EntitlementRule> findByPlanId(UUID planId);
}

interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    @Query("select s from Subscription s where s.userId = :userId and s.status in :statuses order by s.createdAt desc")
    List<Subscription> findByUserAndStatuses(@Param("userId") UUID userId, @Param("statuses") Collection<Subscription.Status> statuses);

    List<Subscription> findTop200ByStatusAndCurrentPeriodEndBefore(Subscription.Status status, Instant before);

    List<Subscription> findTop200ByStatusAndGraceUntilBefore(Subscription.Status status, Instant before);

    List<Subscription> findTop200ByStatusAndCreatedAtBefore(Subscription.Status status, Instant before);

    Page<Subscription> findByStatus(Subscription.Status status, Pageable pageable);
}

interface SubscriptionEventRepository extends JpaRepository<SubscriptionEvent, UUID> {
    boolean existsByIdempotencyKey(String key);

    List<SubscriptionEvent> findBySubscriptionIdOrderByOccurredAtDesc(UUID subscriptionId);

    @Query("select e from SubscriptionEvent e where e.eventType = com.bprr.lms.subscription.internal.SubscriptionEvent.Type.PAYMENT_CAPTURED and e.occurredAt >= :from and e.occurredAt < :to")
    List<SubscriptionEvent> capturedBetween(@Param("from") Instant from, @Param("to") Instant to);
}
