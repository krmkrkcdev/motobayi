package com.motobayi;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.support.IntegrationTest;
import com.motobayi.support.SeedUsers;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Duman testi: uygulama gerçek altyapıyla açılıyor mu, Flyway migration'ları uygulanıyor mu,
 * hata modeli ve açık uç noktalar sözleşmeye uyuyor mu?
 */
@IntegrationTest
@Import(ApplicationIT.ProbeController.class)
class ApplicationIT {

    @Autowired
    RestTestClient http;

    @Test
    void healthIsPublicAndUp() {
        http.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void domainErrorsAreReturnedAsProblemDetails() {
        http.get().uri("/api/test/domain-error")
                .header("Authorization", "Bearer " + TestSecurityConfig.tokenFor(SeedUsers.KADIKOY_TECHNICIAN))
                .exchange()
                .expectStatus().isEqualTo(422)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.code").isEqualTo("stock.insufficient")
                .jsonPath("$.status").isEqualTo(422)
                .jsonPath("$.type").isEqualTo("https://motobayi.local/problems/stock.insufficient");
    }

    @Test
    void exposesOpenApiDocumentPublicly() {
        http.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.openapi").exists();
    }

    @Test
    void exposesPrometheusMetrics() {
        http.get().uri("/actuator/prometheus").exchange().expectStatus().isOk();
    }

    @Test
    void unknownNonApiPathsAreDenied() {
        http.get().uri("/actuator/env").exchange().expectStatus().isUnauthorized();
    }

    /** Sadece testte var olan, hata modelini tetiklemek için küçük bir uç nokta. */
    @TestConfiguration
    @RestController
    static class ProbeController {
        @GetMapping("/api/test/domain-error")
        String fail() {
            throw new DomainException("stock.insufficient", "Yeterli stok yok");
        }
    }
}
