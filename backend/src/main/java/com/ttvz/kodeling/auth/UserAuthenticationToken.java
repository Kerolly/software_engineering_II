package com.ttvz.kodeling.auth;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.AbstractOAuth2TokenAuthenticationToken;

import java.util.List;
import java.util.Map;

public final class UserAuthenticationToken
    extends AbstractOAuth2TokenAuthenticationToken<Jwt> {

    UserAuthenticationToken(Jwt jwt, UserPrincipal principal) {
        super(
            jwt,
            principal,
            jwt,
            List.of(new SimpleGrantedAuthority(
                "ROLE_" + principal.role().name()
            ))
        );

        setAuthenticated(true);
    }

    @Override
    public UserPrincipal getPrincipal() {
        return (UserPrincipal) super.getPrincipal();
    }

    @Override
    public String getName() {
        return getPrincipal().authSubject();
    }

    @Override
    public Map<String, Object> getTokenAttributes() {
        return getToken().getClaims();
    }
}
