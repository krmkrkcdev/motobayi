package com.motobayi.support;

import com.motobayi.identity.application.port.IdentityProviderPort;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Testlerde Keycloak yerine:
 * <ul>
 *   <li>Testin kendi RSA anahtarıyla imzaladığı JWT'ler. Backend bu anahtarla imza doğrular;
 *       yani imza kontrolü, converter ve yetki zinciri gerçekten çalışır, sadece token'ı veren taraf sahtedir.</li>
 *   <li>{@link FakeIdentityProvider}: kullanıcı oluşturma çağrılarını bellekte tutar.</li>
 * </ul>
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestSecurityConfig {

    private static final KeyPair KEYS = generate();

    @Bean
    JwtDecoder testJwtDecoder() {
        return NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEYS.getPublic()).build();
    }

    @Bean
    @Primary
    FakeIdentityProvider fakeIdentityProvider() {
        return new FakeIdentityProvider();
    }

    public static String tokenFor(UUID userId) {
        try {
            var claims = new JWTClaimsSet.Builder()
                    .subject(userId.toString())
                    .issuer("http://test-issuer")
                    .issueTime(new Date())
                    .expirationTime(Date.from(Instant.now().plusSeconds(300)))
                    .build();
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
            jwt.sign(new RSASSASigner(KEYS.getPrivate()));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static KeyPair generate() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static class FakeIdentityProvider implements IdentityProviderPort {

        public final Map<UUID, NewIdentity> created = new ConcurrentHashMap<>();
        public final Set<UUID> disabled = ConcurrentHashMap.newKeySet();

        @Override
        public UUID createUser(NewIdentity identity) {
            UUID id = UUID.randomUUID();
            created.put(id, identity);
            return id;
        }

        @Override
        public void deleteUser(UUID id) {
            created.remove(id);
        }

        @Override
        public void setEnabled(UUID id, boolean enabled) {
            if (enabled) disabled.remove(id); else disabled.add(id);
        }
    }
}
