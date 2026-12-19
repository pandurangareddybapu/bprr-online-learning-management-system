package com.bprr.lms.identity.internal;

import com.bprr.lms.identity.IdentityApi;
import com.bprr.lms.identity.UserAccountDeleted;
import com.bprr.lms.identity.UserSummary;
import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.error.ApiException;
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
class IdentityService implements IdentityApi {
    private final UserRepository users;
    private final LearnerProfileRepository learnerProfiles;
    private final UserProvisioningService provisioning;
    private final Auditor auditor;
    private final ApplicationEventPublisher events;

    IdentityService(UserRepository users, LearnerProfileRepository learnerProfiles, UserProvisioningService provisioning,
                    Auditor auditor, ApplicationEventPublisher events) {
        this.users = users;
        this.learnerProfiles = learnerProfiles;
        this.provisioning = provisioning;
        this.auditor = auditor;
        this.events = events;
    }

    static UserSummary toSummary(User u) {
        return new UserSummary(u.getId(), u.getEmail(), u.getDisplayName(), u.getAvatarUrl(), u.getStatus().name(), u.getLocale(), u.getTimeZone());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findUser(UUID userId) {
        return users.findById(userId).map(IdentityService::toSummary);
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummary getUser(UUID userId) {
        return findUser(userId).orElseThrow(() -> ApiException.notFound("User", userId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UserSummary> getUsers(Collection<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        return users.findByIdIn(new HashSet<>(userIds)).stream().map(IdentityService::toSummary)
                .collect(Collectors.toMap(UserSummary::id, Function.identity()));
    }

    @Override
    public void grantRole(UUID userId, String role) {
        if (users.roleExists(role) == 0) throw ApiException.badRequest("unknown_role", "Unknown role " + role);
        User u = load(userId);
        if (u.getRoles().add(role)) {
            provisioning.evict(u.getExternalId());
            auditor.record("user.role_granted", "user", userId, role);
        }
    }

    @Override
    public void revokeRole(UUID userId, String role) {
        User u = load(userId);
        if (u.getRoles().remove(role)) {
            provisioning.evict(u.getExternalId());
            auditor.record("user.role_revoked", "user", userId, role);
        }
    }

    User load(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User", id));
    }

    LearnerProfile profile(UUID userId) {
        return learnerProfiles.findById(userId).orElseGet(() -> learnerProfiles.save(new LearnerProfile(userId)));
    }

    User updateMe(UUID id, MeController.UpdateMeRequest req) {
        User u = load(id);
        u.updateProfile(req.displayName(), req.avatarUrl(), req.phone(), req.locale(), req.timeZone());
        profile(id).update(req.headline(), req.interests(), req.marketingConsent());
        provisioning.evict(u.getExternalId());
        return u;
    }

    void deleteMe(UUID id) {
        User u = load(id);
        String externalId = u.getExternalId();
        u.anonymize();
        provisioning.evict(externalId);
        auditor.record("user.deleted", "user", id, "self-service erasure");
        events.publishEvent(new UserAccountDeleted(id));
    }

    @Transactional(readOnly = true)
    Page<User> search(String q, User.Status status, Pageable pageable) {
        return users.search(q == null || q.isBlank() ? null : q, status, pageable);
    }

    void suspend(UUID id, String reason) {
        User u = load(id);
        if (u.getRoles().contains("ADMIN")) throw ApiException.rule("cannot_suspend_admin", "Administrators cannot be suspended here");
        u.suspend();
        provisioning.evict(u.getExternalId());
        auditor.record("user.suspended", "user", id, reason);
    }

    void reinstate(UUID id) {
        User u = load(id);
        u.reinstate();
        provisioning.evict(u.getExternalId());
        auditor.record("user.reinstated", "user", id, null);
    }
}
