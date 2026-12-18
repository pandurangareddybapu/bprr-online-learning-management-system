package com.bprr.lms.subscription;

import java.util.UUID;

public record SubscriptionPastDue(UUID subscriptionId, UUID userId, java.time.Instant graceUntil) {}
