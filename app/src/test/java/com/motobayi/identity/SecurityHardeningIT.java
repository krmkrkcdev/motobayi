package com.motobayi.identity;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static com.motobayi.support.SeedUsers.PLATFORM_ADMIN;
import static org.assertj.core.api.Assertions.assertThat;

/** Aşama 8: güvenlik başlıkları ve yanıt sıkıştırması gerçek HTTP üzerinden. */
@IntegrationTest
class SecurityHardeningIT {

    @Autowired
    RestTestClient http;

    @LocalServerPort
    int port;

    @Test
    void apiResponsesCarrySecurityHeaders() {
        as().get().uri("/api/v1/me").exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY")
                .expectHeader().valueEquals("Referrer-Policy", "no-referrer")
                .expectHeader().valueMatches("Content-Security-Policy", ".*frame-ancestors 'none'.*")
                .expectHeader().valueEquals("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
    }

    @Test
    void errorResponsesToo() {
        http.get().uri("/api/v1/me").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("X-Frame-Options", "DENY");
    }

    /** Sıkıştırma Tomcat düzeyinde: test istemcisinin araya girmemesi için düz JDK HttpClient ile gerçek port. */
    @Test
    void largeJsonIsCompressedWhenClientAccepts() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/catalog/parts?size=100"))
                .header("Authorization", "Bearer " + TestSecurityConfig.tokenFor(PLATFORM_ADMIN))
                .header("Accept-Encoding", "gzip").build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<byte[]> compressed = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            assertThat(compressed.statusCode()).isEqualTo(200);
            assertThat(compressed.headers().firstValue("Content-Encoding")).hasValue("gzip");

            HttpResponse<byte[]> plain = client.send(HttpRequest.newBuilder(request, (n, v) -> !n.equalsIgnoreCase("Accept-Encoding")).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertThat(plain.headers().firstValue("Content-Encoding")).isEmpty();
            assertThat(compressed.body().length).as("sıkıştırılmış yanıt en az 3 kat küçük").isLessThan(plain.body().length / 3);
        }
    }

    private RestTestClient as() {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(PLATFORM_ADMIN)).build();
    }
}
