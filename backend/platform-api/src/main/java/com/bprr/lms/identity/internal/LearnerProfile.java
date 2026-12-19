package com.bprr.lms.identity.internal;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "learner_profiles")
public class LearnerProfile {
    @Id
    @Column(name = "user_id")
    private UUID userId;
    private String headline;
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> interests = new ArrayList<>();
    @Column(name = "marketing_consent", nullable = false)
    private boolean marketingConsent;
    @Column(name = "consent_updated_at")
    private Instant consentUpdatedAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
    @Version
    private Long version;

    protected LearnerProfile() {}

    public LearnerProfile(UUID userId) { this.userId = userId; }

    public void update(String headline, List<String> interests, Boolean marketingConsent) {
        if (headline != null) this.headline = headline;
        if (interests != null) this.interests = new ArrayList<>(interests);
        if (marketingConsent != null && marketingConsent != this.marketingConsent) {
            this.marketingConsent = marketingConsent;
            this.consentUpdatedAt = Instant.now();
        }
        this.updatedAt = Instant.now();
    }

    public String getHeadline() { return headline; }
    public List<String> getInterests() { return interests; }
    public boolean isMarketingConsent() { return marketingConsent; }
}
