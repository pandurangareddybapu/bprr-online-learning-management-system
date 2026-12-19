package com.bprr.lms.subscription;

import java.util.UUID;

public record SubscriptionPaymentFailed(UUID subscriptionId, UUID userId, String reason) {}
