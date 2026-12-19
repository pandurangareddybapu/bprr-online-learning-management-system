package com.bprr.lms.instructor.internal;

import com.bprr.lms.shared.domain.BaseEntity;
import com.bprr.lms.shared.error.ApiException;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "instructor_profiles")
public class InstructorProfile extends BaseEntity {
    public enum Status { PENDING, APPROVED, REJECTED, SUSPENDED }

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;
    @Column(name = "display_name", nullable = false)
    private String displayName;
    private String headline;
    private String bio;
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]", nullable = false)
    private List<String> expertise = new ArrayList<>();
    @Column(name = "website_url")
    private String websiteUrl;
    @Column(name = "avatar_url")
    private String avatarUrl;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;
    @Column(name = "rejection_reason")
    private String rejectionReason;
    @Column(name = "kyc_status", nullable = false)
    private String kycStatus = "NOT_STARTED";
    @Column(name = "payout_method")
    private String payoutMethod;
    @Column(name = "payout_account_ref")
    private String payoutAccountRef;
    @Column(name = "payout_account_masked")
    private String payoutAccountMasked;
    private String gstin;
    @Column(name = "approved_at")
    private Instant approvedAt;
    @Column(name = "approved_by")
    private UUID approvedBy;

    protected InstructorProfile() {}

    public InstructorProfile(UUID userId) {
        this.userId = userId;
    }

    public void edit(String displayName, String headline, String bio, List<String> expertise, String websiteUrl, String avatarUrl, String gstin) {
        if (displayName != null) this.displayName = displayName;
        if (headline != null) this.headline = headline;
        if (bio != null) this.bio = bio;
        if (expertise != null) this.expertise = new ArrayList<>(expertise);
        if (websiteUrl != null) this.websiteUrl = websiteUrl;
        if (avatarUrl != null) this.avatarUrl = avatarUrl;
        if (gstin != null) this.gstin = gstin.isBlank() ? null : gstin;
    }

    /** Re-application after rejection returns the profile to review. */
    public void resubmit() {
        if (status == Status.REJECTED) {
            status = Status.PENDING;
            rejectionReason = null;
        }
    }

    public void approve(UUID adminId) {
        if (status != Status.PENDING && status != Status.SUSPENDED)
            throw ApiException.rule("invalid_state", "Only pending or suspended instructors can be approved");
        status = Status.APPROVED;
        approvedAt = Instant.now();
        approvedBy = adminId;
        rejectionReason = null;
    }

    public void reject(String reason) {
        if (status != Status.PENDING) throw ApiException.rule("invalid_state", "Only pending applications can be rejected");
        status = Status.REJECTED;
        rejectionReason = reason;
    }

    public void suspend(String reason) {
        if (status != Status.APPROVED) throw ApiException.rule("invalid_state", "Only approved instructors can be suspended");
        status = Status.SUSPENDED;
        rejectionReason = reason;
    }

    public void setPayoutAccount(String method, String ref, String masked) {
        this.payoutMethod = method;
        this.payoutAccountRef = ref;
        this.payoutAccountMasked = masked;
        this.kycStatus = "SUBMITTED";
    }

    public UUID getUserId() { return userId; }
    public String getDisplayName() { return displayName; }
    public String getHeadline() { return headline; }
    public String getBio() { return bio; }
    public List<String> getExpertise() { return expertise; }
    public String getWebsiteUrl() { return websiteUrl; }
    public String getAvatarUrl() { return avatarUrl; }
    public Status getStatus() { return status; }
    public String getRejectionReason() { return rejectionReason; }
    public String getKycStatus() { return kycStatus; }
    public String getPayoutMethod() { return payoutMethod; }
    public String getPayoutAccountRef() { return payoutAccountRef; }
    public String getPayoutAccountMasked() { return payoutAccountMasked; }
    public String getGstin() { return gstin; }
    public Instant getApprovedAt() { return approvedAt; }
}
