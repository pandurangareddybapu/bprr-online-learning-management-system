package com.bprr.lms.identity.internal;

import com.bprr.lms.shared.security.AuthenticatedUser;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Authentication whose principal is the platform {@link AuthenticatedUser}; credentials hold the validated JWT. */
final class LmsAuthenticationToken extends AbstractAuthenticationToken {
    private final AuthenticatedUser user;
    private final Jwt jwt;

    LmsAuthenticationToken(AuthenticatedUser user, Jwt jwt) {
        super(authorities(user));
        this.user = user;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    private static Collection<GrantedAuthority> authorities(AuthenticatedUser user) {
        List<GrantedAuthority> list = new ArrayList<>();
        user.roles().forEach(r -> list.add(new SimpleGrantedAuthority("ROLE_" + r)));
        user.permissions().forEach(p -> list.add(new SimpleGrantedAuthority(p)));
        return list;
    }

    @Override public Object getCredentials() { return jwt; }
    @Override public Object getPrincipal() { return user; }
    @Override public String getName() { return user.id().toString(); }
}
