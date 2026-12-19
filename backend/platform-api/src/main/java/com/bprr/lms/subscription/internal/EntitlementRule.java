package com.bprr.lms.subscription.internal;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

/** Which catalog slice a plan unlocks: category_id NULL = every subscription-eligible course. */
@Entity
@Table(name = "entitlement_rules")
class EntitlementRule {
    @Id
    private UUID id;
    @Column(name = "plan_id")
    private UUID planId;
    @Column(name = "category_id")
    private UUID categoryId;
    @Column(name = "created_at")
    private Instant createdAt;

    protected EntitlementRule() {}

    EntitlementRule(UUID id, UUID planId, UUID categoryId) {
        this.id = id;
        this.planId = planId;
        this.categoryId = categoryId;
        this.createdAt = Instant.now();
    }

    UUID getPlanId() { return planId; }
    UUID getCategoryId() { return categoryId; }
}
