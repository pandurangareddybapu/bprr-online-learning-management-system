package com.bprr.lms.subscription;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionApi {
    /** True when the user has a subscription in good standing (active, or past due within grace) covering the category. */
    boolean hasAccess(UUID userId, UUID categoryId);

    Optional<SubscriptionInfo> current(UUID userId);

    /** Captured subscription charges in [from, to), for revenue-share allocation. */
    List<Charge> chargesBetween(Instant from, Instant to);

    record Charge(UUID subscriptionId, UUID paymentId, long amountMinor, long taxMinor, Instant capturedAt) {}
}
