package com.bprr.lms.subscription;

import java.util.UUID;

public record SubscriptionActivated(UUID subscriptionId, UUID userId, String planName, java.time.Instant periodEnd) {}
