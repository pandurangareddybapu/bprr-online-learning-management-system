package com.bprr.lms.subscription;

import java.time.Instant;
import java.util.UUID;

public record SubscriptionInfo(UUID id, UUID userId, String planCode, String planName, String billingPeriod, long priceMinor, String status,
                               Instant currentPeriodStart, Instant currentPeriodEnd, Instant graceUntil, boolean cancelAtPeriodEnd,
                               String pendingPlanCode) {}
