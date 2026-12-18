package com.motobayi.identity.adapter.in.security;

import com.motobayi.identity.api.CurrentUser;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Doğrulanmış istek: principal bizim {@link CurrentUser}, authority'ler "SAYFA:SEVİYE". */
class UserAuthentication extends AbstractAuthenticationToken {

    private final CurrentUser user;
    private final Jwt token;

    UserAuthentication(CurrentUser user, Jwt token) {
        super(user.authorities().stream().map(SimpleGrantedAuthority::new).toList());
        this.user = user;
        this.token = token;
        setAuthenticated(true);
    }

    @Override
    public CurrentUser getPrincipal() {
        return user;
    }

    @Override
    public Jwt getCredentials() {
        return token;
    }

    @Override
    public String getName() {
        return user.username();
    }
}
