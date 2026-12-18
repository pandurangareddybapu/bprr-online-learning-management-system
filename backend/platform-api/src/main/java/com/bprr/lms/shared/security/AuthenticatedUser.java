package com.bprr.lms.shared.security;

import java.io.Serializable;
import java.util.Set;
import java.util.UUID;

/** The authenticated platform user resolved from a validated OIDC access token. */
public record AuthenticatedUser(
        UUID id,
        String externalId,
        String email,
        String displayName,
        Set<String> roles,
        Set<String> permissions,
        boolean mfaAuthenticated) implements Serializable {

    public boolean hasRole(String role) { return roles.contains(role); }
    public boolean isAdmin() { return roles.contains(Roles.ADMIN); }
    public boolean isInstructor() { return roles.contains(Roles.INSTRUCTOR); }
    public boolean can(String permission) { return permissions.contains(permission); }
}
