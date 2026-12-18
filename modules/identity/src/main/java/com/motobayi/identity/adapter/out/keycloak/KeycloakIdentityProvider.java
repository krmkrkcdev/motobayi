package com.motobayi.identity.adapter.out.keycloak;

import com.motobayi.identity.application.port.IdentityProviderPort;
import com.motobayi.shared.domain.DomainException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keycloak Admin REST API adapter'ı.
 *
 * <p>Kimlik doğrulama: "client credentials" akışı. Backend, kendi servis hesabıyla (motobayi-backend)
 * token alır; bu hesabın Keycloak'ta yalnızca kullanıcı yönetme yetkisi vardır (en az yetki ilkesi).
 * Kullanıcı ekleme nadir bir işlem olduğu için token'ı her çağrıda yeniden alıyoruz; sık çağrılsaydı
 * süresi dolana kadar önbelleklerdik.
 */
@Component
@EnableConfigurationProperties(KeycloakProperties.class)
class KeycloakIdentityProvider implements IdentityProviderPort {

    private final KeycloakProperties props;
    private final RestClient http;

    KeycloakIdentityProvider(KeycloakProperties props, RestClient.Builder builder) {
        this.props = props;
        this.http = builder.baseUrl(props.baseUrl()).build();
    }

    @Override
    public UUID createUser(NewIdentity identity) {
        Map<String, Object> body = Map.of(
                "username", identity.username(),
                "email", identity.email(),
                "firstName", identity.firstName(),
                "lastName", identity.lastName(),
                "enabled", true,
                "emailVerified", true,
                "credentials", List.of(Map.of(
                        "type", "password", "value", identity.temporaryPassword(), "temporary", true)));
        try {
            URI location = http.post()
                    .uri("/admin/realms/{realm}/users", props.realm())
                    .headers(h -> h.setBearerAuth(serviceToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders().getLocation();
            // Keycloak yeni kullanıcının adresini Location başlığında döner: .../users/{id}
            String path = location.getPath();
            return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
        } catch (HttpClientErrorException.Conflict e) {
            throw new DomainException("user.username-taken", "Kullanıcı adı ya da e-posta kimlik sağlayıcıda zaten kayıtlı");
        }
    }

    @Override
    public void deleteUser(UUID id) {
        try {
            http.delete()
                    .uri("/admin/realms/{realm}/users/{id}", props.realm(), id)
                    .headers(h -> h.setBearerAuth(serviceToken()))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() != HttpStatus.NOT_FOUND) {
                throw e;
            }
        }
    }

    @Override
    public void setEnabled(UUID id, boolean enabled) {
        http.put()
                .uri("/admin/realms/{realm}/users/{id}", props.realm(), id)
                .headers(h -> h.setBearerAuth(serviceToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("enabled", enabled))
                .retrieve()
                .toBodilessEntity();
    }

    private String serviceToken() {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", props.clientId());
        form.add("client_secret", props.clientSecret());
        Map<?, ?> response = http.post()
                .uri("/realms/{realm}/protocol/openid-connect/token", props.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
        return (String) response.get("access_token");
    }
}
