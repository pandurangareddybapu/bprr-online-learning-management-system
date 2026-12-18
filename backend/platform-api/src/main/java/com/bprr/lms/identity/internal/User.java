package com.bprr.lms.identity.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
public class User extends BaseEntity {

    public enum Status { ACTIVE, SUSPENDED, DELETED }

    @Column(name = "external_id", nullable = false, unique = true)
    private String externalId;
    @Column(nullable = false)
    private String email;
    @Column(name = "display_name", nullable = false)
    private String displayName;
    @Column(name = "avatar_url")
    private String avatarUrl;
    private String phone;
    @Column(nullable = false)
    private String locale = "en-IN";
    @Column(name = "time_zone", nullable = false)
    private String timeZone = "Asia/Kolkata";
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.ACTIVE;
    @Column(name = "deleted_at")
    private Instant deletedAt;
    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role_code")
    private Set<String> roles = new HashSet<>();

    protected User() {}

    public User(String externalId, String email, String displayName) {
        this.externalId = externalId;
        this.email = email;
        this.displayName = displayName;
    }

    public void syncFromToken(String email, String displayName) {
        if (email != null && !email.equalsIgnoreCase(this.email)) this.email = email;
        if (displayName != null && !displayName.isBlank() && !displayName.equals(this.displayName)) this.displayName = displayName;
    }

    public void updateProfile(String displayName, String avatarUrl, String phone, String locale, String timeZone) {
        if (displayName != null) this.displayName = displayName;
        if (avatarUrl != null) this.avatarUrl = avatarUrl;
        if (phone != null) this.phone = phone;
        if (locale != null) this.locale = locale;
        if (timeZone != null) this.timeZone = timeZone;
    }

    /** GDPR/DPDP-style erasure: anonymize PII, keep the row for financial/audit integrity. */
    public void anonymize() {
        this.status = Status.DELETED;
        this.deletedAt = Instant.now();
        this.email = "deleted+" + getId() + "@invalid.local";
        this.displayName = "Deleted user";
        this.avatarUrl = null;
        this.phone = null;
        this.externalId = "deleted:" + getId();
        this.roles.clear();
    }

    public void suspend() { this.status = Status.SUSPENDED; }
    public void reinstate() { if (status == Status.SUSPENDED) this.status = Status.ACTIVE; }
    public void touch(Instant now) { this.lastSeenAt = now; }

    public String getExternalId() { return externalId; }
    public String getEmail() { return email; }
    public String getDisplayName() { return displayName; }
    public String getAvatarUrl() { return avatarUrl; }
    public String getPhone() { return phone; }
    public String getLocale() { return locale; }
    public String getTimeZone() { return timeZone; }
    public Status getStatus() { return status; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public Set<String> getRoles() { return roles; }
}
