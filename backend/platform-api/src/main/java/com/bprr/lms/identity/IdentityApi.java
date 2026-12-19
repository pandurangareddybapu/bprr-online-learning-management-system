package com.bprr.lms.identity;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Public API of the identity module for other modules. */
public interface IdentityApi {
    Optional<UserSummary> findUser(UUID userId);

    UserSummary getUser(UUID userId);

    Map<UUID, UserSummary> getUsers(Collection<UUID> userIds);

    void grantRole(UUID userId, String role);

    void revokeRole(UUID userId, String role);
}
