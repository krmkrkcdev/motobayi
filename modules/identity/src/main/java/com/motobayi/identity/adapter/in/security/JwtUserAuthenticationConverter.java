package com.motobayi.identity.adapter.in.security;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.application.PrincipalService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * İmzası doğrulanmış JWT'yi uygulama kullanıcısına çevirir.
 *
 * <p>Token geçerli olsa bile kullanıcı bizde yoksa ya da pasifse istek 401 ile reddedilir. Böylece
 * pasif yapılan bir kullanıcının elindeki, süresi henüz dolmamış token da çalışmaz
 * (principal cache'i pasifleştirmede temizlendiği için etki anında olur).
 */
@Component
class JwtUserAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final PrincipalService principals;

    JwtUserAuthenticationConverter(PrincipalService principals) {
        this.principals = principals;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidBearerTokenException("Token'da geçerli bir kullanıcı kimliği yok");
        }
        CurrentUser user = principals.load(userId);
        if (user == null) {
            throw new InvalidBearerTokenException("Kullanıcı bulunamadı ya da pasif");
        }
        return new UserAuthentication(user, jwt);
    }
}
