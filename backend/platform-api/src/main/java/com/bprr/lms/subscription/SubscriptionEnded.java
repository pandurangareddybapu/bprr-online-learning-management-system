package com.bprr.lms.subscription;

import java.util.UUID;

public record SubscriptionEnded(UUID subscriptionId, UUID userId, String reason) {}
