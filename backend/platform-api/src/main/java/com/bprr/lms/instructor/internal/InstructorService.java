package com.bprr.lms.instructor.internal;

import com.bprr.lms.identity.IdentityApi;
import com.bprr.lms.instructor.*;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.security.Roles;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
class InstructorService implements InstructorApi {
    private final InstructorProfileRepository profiles;
    private final IdentityApi identity;
    private final ApplicationEventPublisher events;
    private final Auditor auditor;
    private final ObjectProvider<PayoutAccountRegistrar> registrar;

    InstructorService(InstructorProfileRepository profiles, IdentityApi identity, ApplicationEventPublisher events, Auditor auditor,
                      ObjectProvider<PayoutAccountRegistrar> registrar) {
        this.profiles = profiles;
        this.identity = identity;
        this.events = events;
        this.auditor = auditor;
        this.registrar = registrar;
    }

    static InstructorInfo toInfo(InstructorProfile p) {
        return new InstructorInfo(p.getUserId(), p.getDisplayName(), p.getHeadline(), p.getBio(), p.getAvatarUrl(),
                List.copyOf(p.getExpertise()), p.getStatus().name());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InstructorInfo> find(UUID userId) {
        return profiles.findByUserId(userId).map(InstructorService::toInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, InstructorInfo> findAll(Collection<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        return profiles.findByUserIdIn(new HashSet<>(userIds)).stream().map(InstructorService::toInfo)
                .collect(Collectors.toMap(InstructorInfo::userId, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isApproved(UUID userId) {
        return profiles.findByUserId(userId).map(p -> p.getStatus() == InstructorProfile.Status.APPROVED).orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PayoutAccount> payoutAccount(UUID userId) {
        return profiles.findByUserId(userId).filter(p -> p.getPayoutAccountRef() != null)
                .map(p -> new PayoutAccount(userId, p.getPayoutMethod(), p.getPayoutAccountRef(), p.getPayoutAccountMasked()));
    }

    InstructorProfile apply(UUID userId, InstructorController.ProfileRequest req) {
        InstructorProfile p = profiles.findByUserId(userId).orElse(null);
        if (p != null && p.getStatus() != InstructorProfile.Status.REJECTED)
            throw ApiException.conflict("already_applied", "An instructor profile already exists with status " + p.getStatus());
        if (p == null) p = new InstructorProfile(userId);
        String name = req.displayName() != null ? req.displayName() : identity.getUser(userId).displayName();
        p.edit(name, req.headline(), req.bio(), req.expertise(), req.websiteUrl(), req.avatarUrl(), req.gstin());
        p.resubmit();
        profiles.save(p);
        auditor.record("instructor.applied", "instructor", userId, null);
        return p;
    }

    InstructorProfile mine(UUID userId) {
        return profiles.findByUserId(userId).orElseThrow(() -> ApiException.notFound("Instructor profile for user", userId));
    }

    InstructorProfile update(UUID userId, InstructorController.ProfileRequest req) {
        InstructorProfile p = mine(userId);
        p.edit(req.displayName(), req.headline(), req.bio(), req.expertise(), req.websiteUrl(), req.avatarUrl(), req.gstin());
        return p;
    }

    InstructorProfile setPayout(UUID userId, PayoutAccountRegistrar.PayoutDetails details) {
        InstructorProfile p = mine(userId);
        if (p.getStatus() != InstructorProfile.Status.APPROVED) throw ApiException.rule("not_approved", "Instructor is not approved");
        PayoutAccountRegistrar r = registrar.getIfAvailable();
        if (r == null) throw ApiException.rule("payouts_unavailable", "Payout provider is not configured");
        var registered = r.register(userId, p.getDisplayName(), details);
        p.setPayoutAccount(details.method(), registered.providerRef(), registered.masked());
        auditor.record("instructor.payout_account_updated", "instructor", userId, details.method() + " " + registered.masked());
        return p;
    }

    @Transactional(readOnly = true)
    Page<InstructorProfile> byStatus(InstructorProfile.Status status, Pageable pageable) {
        return status == null ? profiles.findAll(pageable) : profiles.findByStatus(status, pageable);
    }

    void approve(UUID userId, UUID adminId) {
        InstructorProfile p = mine(userId);
        p.approve(adminId);
        identity.grantRole(userId, Roles.INSTRUCTOR);
        auditor.record("instructor.approved", "instructor", userId, null);
        events.publishEvent(new InstructorApproved(userId, p.getDisplayName()));
    }

    void reject(UUID userId, String reason) {
        InstructorProfile p = mine(userId);
        p.reject(reason);
        auditor.record("instructor.rejected", "instructor", userId, reason);
        events.publishEvent(new InstructorRejected(userId, reason));
    }

    void suspend(UUID userId, String reason) {
        InstructorProfile p = mine(userId);
        p.suspend(reason);
        identity.revokeRole(userId, Roles.INSTRUCTOR);
        auditor.record("instructor.suspended", "instructor", userId, reason);
    }
}
