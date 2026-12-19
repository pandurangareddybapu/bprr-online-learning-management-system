package com.bprr.lms.identity.internal;

import com.bprr.lms.shared.audit.Auditor;
import com.bprr.lms.shared.security.AuthenticatedUser;
import com.bprr.lms.shared.security.Roles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Just-in-time provisioning: maps a validated Keycloak access token to a platform user.
 * Authorities = platform roles (DB) + Keycloak realm role ADMIN + permissions of those roles.
 * Results are cached briefly per JVM; role/status changes evict the entry locally (other nodes converge within the TTL).
 */
@Service
class UserProvisioningService {
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);
    private static final Set<String> TRUSTED_IDP_ROLES = Set.of(Roles.ADMIN);

    private final UserRepository users;
    private final LearnerProfileRepository learnerProfiles;
    private final TransactionTemplate tx;
    private final Auditor auditor;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(UUID id, String email, String name, Set<String> roles, Set<String> permissions, String status, Instant at) {}

    UserProvisioningService(UserRepository users, LearnerProfileRepository learnerProfiles, TransactionTemplate tx, Auditor auditor) {
        this.users = users;
        this.learnerProfiles = learnerProfiles;
        this.tx = tx;
        this.auditor = auditor;
    }

    AuthenticatedUser resolve(Jwt jwt) {
        String sub = jwt.getSubject();
        Cached c = cache.get(sub);
        if (c == null || c.at.plus(CACHE_TTL).isBefore(Instant.now())) {
            c = load(jwt);
            cache.put(sub, c);
            if (cache.size() > 50_000) cache.clear();
        }
        if (!"ACTIVE".equals(c.status)) throw new LockedException("Account is " + c.status.toLowerCase(Locale.ROOT));

        Set<String> roles = new HashSet<>(c.roles);
        idpRoles(jwt).stream().filter(TRUSTED_IDP_ROLES::contains).forEach(roles::add);
        Set<String> permissions = c.permissions;
        if (!roles.equals(c.roles)) permissions = tx.execute(s -> users.permissionsFor(roles));
        return new AuthenticatedUser(c.id, sub, c.email, c.name, Set.copyOf(roles), Set.copyOf(permissions), mfa(jwt));
    }

    void evict(String externalId) {
        if (externalId != null) cache.remove(externalId);
    }

    private Cached load(Jwt jwt) {
        String email = Optional.ofNullable(jwt.getClaimAsString("email")).orElse(jwt.getSubject() + "@users.noemail.local");
        String name = Optional.ofNullable(jwt.getClaimAsString("name"))
                .or(() -> Optional.ofNullable(jwt.getClaimAsString("preferred_username"))).orElse(email);
        try {
            return tx.execute(s -> loadOrCreate(jwt.getSubject(), email, name));
        } catch (DataIntegrityViolationException race) {
            // Concurrent first requests for the same user: the other transaction won; read its row.
            return tx.execute(s -> loadOrCreate(jwt.getSubject(), email, name));
        }
    }

    private Cached loadOrCreate(String sub, String email, String name) {
        User user = users.findByExternalId(sub).orElse(null);
        Instant now = Instant.now();
        if (user == null) {
            user = new User(sub, email, name);
            user.getRoles().add(Roles.LEARNER);
            user.touch(now);
            users.saveAndFlush(user);
            learnerProfiles.save(new LearnerProfile(user.getId()));
            auditor.record("user.provisioned", "user", user.getId(), null);
        } else {
            user.syncFromToken(email, name);
            if (user.getLastSeenAt() == null || user.getLastSeenAt().isBefore(now.minus(Duration.ofMinutes(15)))) user.touch(now);
        }
        Set<String> roles = Set.copyOf(user.getRoles());
        Set<String> perms = roles.isEmpty() ? Set.of() : Set.copyOf(users.permissionsFor(roles));
        return new Cached(user.getId(), user.getEmail(), user.getDisplayName(), roles, perms, user.getStatus().name(), now);
    }

    @SuppressWarnings("unchecked")
    private static Collection<String> idpRoles(Jwt jwt) {
        Object realmAccess = jwt.getClaims().get("realm_access");
        if (realmAccess instanceof Map<?, ?> m && m.get("roles") instanceof Collection<?> r) return (Collection<String>) r;
        return List.of();
    }

    /** Keycloak sets 'amr' (with otp/mfa) or an elevated 'acr' when a second factor was used. */
    private static boolean mfa(Jwt jwt) {
        List<String> amr = jwt.getClaimAsStringList("amr");
        if (amr != null && amr.stream().anyMatch(a -> a.equalsIgnoreCase("otp") || a.equalsIgnoreCase("mfa") || a.equalsIgnoreCase("webauthn"))) return true;
        String acr = jwt.getClaimAsString("acr");
        return acr != null && (acr.equals("2") || acr.equalsIgnoreCase("mfa") || acr.equalsIgnoreCase("gold"));
    }
}
