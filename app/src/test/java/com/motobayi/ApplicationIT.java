package com.motobayi;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Duman testi: uygulama gerçek PostgreSQL ile açılıyor mu, Flyway migration'ları uygulanıyor mu,
 * hata modeli sözleşmeye uyuyor mu?
 */
@IntegrationTest
@Import(ApplicationIT.ProbeController.class)
class ApplicationIT {

    @Autowired
    RestTestClient http;

    @Test
    void startsWithMigratedDatabaseAndReportsHealthy() {
        http.get().uri("/actuator/health").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("UP");
    }

    @Test
    void domainErrorsAreReturnedAsProblemDetails() {
        http.get().uri("/test/domain-error").exchange()
                .expectStatus().isEqualTo(422)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.code").isEqualTo("stock.insufficient")
                .jsonPath("$.status").isEqualTo(422)
                .jsonPath("$.type").isEqualTo("https://motobayi.local/problems/stock.insufficient");
    }

    @Test
    void exposesOpenApiDocument() {
        http.get().uri("/v3/api-docs").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.openapi").exists();
    }

    @Test
    void exposesPrometheusMetrics() {
        http.get().uri("/actuator/prometheus").exchange()
                .expectStatus().isOk();
    }

    /** Sadece testte var olan, hata modelini tetiklemek için küçük bir uç nokta. */
    @TestConfiguration
    @RestController
    static class ProbeController {
        @GetMapping("/test/domain-error")
        String fail() {
            throw new DomainException("stock.insufficient", "Yeterli stok yok");
        }
    }
}
