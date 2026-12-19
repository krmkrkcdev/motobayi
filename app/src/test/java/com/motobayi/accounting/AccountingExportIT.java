package com.motobayi.accounting;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Aşama 6b: kesilen faturanın dış muhasebe programına (simülatör) aktarımı ve Resilience4j katmanları.
 * Simülatör ve devre kesici uygulama genelinde tektir; her test sonunda kusursuz ayara ve kapalı devreye döner.
 */
@IntegrationTest
class AccountingExportIT {

    static final AtomicInteger SERIAL = new AtomicInteger();

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @AfterEach
    void healthySimulator() {
        simulator(0, 0);
        post(PLATFORM_ADMIN, "/api/v1/accounting/exports/circuit/reset", null, 200);
    }

    @Test
    void issuedInvoiceIsExportedOnceEvenIfEventRepeats() {
        Map<?, ?> invoice = issueManual(KADIKOY_OWNER);
        Map<?, ?> export = awaitExport(KADIKOY_OWNER, invoice);
        assertThat(export.get("status")).isEqualTo("EXPORTED");
        assertThat(export.get("attempts")).isEqualTo(1);
        assertThat(export.get("externalRef").toString()).matches("EXT-\\d{7}");
        int calls = externalCalls();

        // Aynı olay yeniden gelir (en az bir kez teslim): dış sistem yeniden çağrılmaz.
        String payload = jdbc.sql("select payload::text from accounting_export where invoice_id = :id")
                .param("id", UUID.fromString(invoice.get("id").toString())).query(String.class).single();
        var record = new ProducerRecord<>("motobayi.accounting.invoice-issued", invoice.get("id").toString(), payload);
        record.headers().add("event-id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(record).join();
        await().during(1, TimeUnit.SECONDS).atMost(3, TimeUnit.SECONDS).until(() -> externalCalls() == calls);
        assertThat(get(KADIKOY_OWNER, "/api/v1/accounting/exports/" + invoice.get("id")).get("attempts")).isEqualTo(1);

        // Listede ve özette görünür; başka bayi göremez.
        assertThat(content(get(KADIKOY_OWNER, "/api/v1/accounting/exports?status=EXPORTED&q=" + invoice.get("number")))).hasSize(1);
        assertThat(content(get(BORNOVA_OWNER, "/api/v1/accounting/exports?q=" + invoice.get("number")))).isEmpty();
        as(BORNOVA_OWNER).get().uri("/api/v1/accounting/exports/" + invoice.get("id")).exchange().expectStatus().isForbidden();
        as(KADIKOY_OWNER).post().uri("/api/v1/accounting/exports/" + invoice.get("id") + "/retry").exchange()
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("export.already-exported");
    }

    @Test
    void transientErrorsAreRetriedThenMarkedFailedAndUserCanRetry() {
        simulator(1, 0);
        int before = externalCalls();
        Map<?, ?> invoice = issueManual(KADIKOY_OWNER);
        Map<?, ?> failed = awaitExport(KADIKOY_OWNER, invoice);
        assertThat(failed.get("status")).isEqualTo("FAILED");
        assertThat(failed.get("lastError").toString()).contains("3 denemeden sonra").contains("503");
        assertThat(externalCalls() - before).isEqualTo(3);   // Retry: ilk deneme + 2 tekrar

        // Kullanıcı yalnızca kendi defterindekini yeniden dener; teknisyenin yetkisi yok.
        as(BORNOVA_OWNER).post().uri("/api/v1/accounting/exports/" + invoice.get("id") + "/retry").exchange().expectStatus().isForbidden();
        as(KADIKOY_TECHNICIAN).post().uri("/api/v1/accounting/exports/" + invoice.get("id") + "/retry").exchange().expectStatus().isForbidden();

        simulator(0, 0);
        Map<?, ?> retried = post(KADIKOY_OWNER, "/api/v1/accounting/exports/" + invoice.get("id") + "/retry", null, 200);
        assertThat(retried.get("status")).isEqualTo("EXPORTED");
        assertThat(retried.get("attempts")).isEqualTo(2);
        assertThat(retried.get("lastError")).isNull();
    }

    @Test
    void slowSystemTimesOut() {
        simulator(0, 1);   // her istek 1 sn sürer, süre sınırı (testte) 300 ms
        Map<?, ?> invoice = issueManual(KADIKOY_OWNER);
        Map<?, ?> failed = awaitExport(KADIKOY_OWNER, invoice);
        assertThat(failed.get("status")).isEqualTo("FAILED");
        assertThat(failed.get("lastError").toString()).contains("süre sınırında yanıt vermedi");
    }

    @Test
    void circuitOpensAfterRepeatedFailuresAndStopsCallingTheSystem() {
        simulator(1, 0);
        // İki fatura × 3 deneme = 6 başarısız çağrı ≥ en az 5 çağrı, hata oranı %100 ≥ %50 → devre açılır.
        awaitExport(KADIKOY_OWNER, issueManual(KADIKOY_OWNER));
        awaitExport(KADIKOY_OWNER, issueManual(KADIKOY_OWNER));
        Map<?, ?> status = get(PLATFORM_ADMIN, "/api/v1/accounting/exports/status");
        assertThat(((Map<?, ?>) status.get("circuit")).get("state")).isEqualTo("OPEN");

        int calls = externalCalls();
        Map<?, ?> third = awaitExport(KADIKOY_OWNER, issueManual(KADIKOY_OWNER));
        assertThat(third.get("status")).isEqualTo("FAILED");
        assertThat(third.get("lastError").toString()).startsWith("Devre açık");
        assertThat(externalCalls()).isEqualTo(calls);   // dış sistem hiç çağrılmadı

        // Bekleme süresi dolunca yarı açık; sağlıklı sistemle deneme çağrıları başarılı olunca devre kapanır.
        simulator(0, 0);
        await().atMost(5, TimeUnit.SECONDS).until(() -> !"OPEN".equals(circuitState()));
        post(KADIKOY_OWNER, "/api/v1/accounting/exports/" + third.get("id") + "/retry", null, 200);
        awaitExport(KADIKOY_OWNER, issueManual(KADIKOY_OWNER));
        assertThat(circuitState()).isEqualTo("CLOSED");
    }

    @Test
    void onlyPlatformTunesSimulatorAndOthersDoNotSeeIt() {
        as(KADIKOY_OWNER).put().uri("/api/v1/accounting/exports/simulator")
                .body(Map.of("minLatencyMs", 0, "maxLatencyMs", 0, "errorRate", 1, "slowRate", 0)).exchange()
                .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("export.platform-only");
        Map<?, ?> dealerView = get(KADIKOY_OWNER, "/api/v1/accounting/exports/status");
        assertThat(dealerView.get("simulator")).isNull();
        assertThat(dealerView.get("maxAttempts")).isEqualTo(3);
        as(PLATFORM_ADMIN).put().uri("/api/v1/accounting/exports/simulator")
                .body(Map.of("minLatencyMs", 500, "maxLatencyMs", 100, "errorRate", 0, "slowRate", 0)).exchange()
                .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("export.invalid-simulator");
        as(PLATFORM_ADMIN).put().uri("/api/v1/accounting/exports/simulator")
                .body(Map.of("minLatencyMs", 0, "maxLatencyMs", 0, "errorRate", 2, "slowRate", 0)).exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void unknownRecordsAreNotFoundWithStableCodes() {
        as(KADIKOY_OWNER).get().uri("/api/v1/accounting/exports/" + UUID.randomUUID()).exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("export.not-found");
        as(KADIKOY_OWNER).get().uri("/api/v1/accounting/accounts/" + UUID.randomUUID()).exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("account.not-found");
        as(KADIKOY_OWNER).get().uri("/api/v1/accounting/payments/" + UUID.randomUUID()).exchange()
                .expectStatus().isNotFound().expectBody().jsonPath("$.code").isEqualTo("payment.not-found");
    }

    // --- yardımcılar ---

    private Map<?, ?> issueManual(UUID user) {
        Map<?, ?> account = post(user, "/api/v1/accounting/accounts", Map.of("kind", "CUSTOMER", "name", "Aktarım Müşteri " + SERIAL.incrementAndGet()), 201);
        Map<?, ?> draft = post(user, "/api/v1/accounting/invoices", Map.of("type", "SALES", "accountId", account.get("id"), "paymentTermDays", 0,
                "lines", List.of(Map.of("description", "Bakım", "quantity", 1, "unitPrice", "1000", "vatRate", 20))), 201);
        return post(user, "/api/v1/accounting/invoices/" + draft.get("id") + "/issue", Map.of("version", draft.get("version")), 200);
    }

    /** Aktarım kaydı oluşup sonuçlanana (sürüyor değil) kadar bekler. */
    private Map<?, ?> awaitExport(UUID user, Map<?, ?> invoice) {
        String uri = "/api/v1/accounting/exports/" + invoice.get("id");
        await().atMost(15, TimeUnit.SECONDS).until(() -> {
            var result = as(user).get().uri(uri).exchange().returnResult(Map.class);
            return result.getStatus().value() == 200 && !"PENDING".equals(result.getResponseBody().get("status"));
        });
        Map<Object, Object> e = new java.util.HashMap<>(get(user, uri));
        e.put("id", invoice.get("id"));
        return e;
    }

    private void simulator(double errorRate, double slowRate) {
        as(PLATFORM_ADMIN).put().uri("/api/v1/accounting/exports/simulator")
                .body(Map.of("minLatencyMs", 0, "maxLatencyMs", 0, "errorRate", errorRate, "slowRate", slowRate)).exchange()
                .expectStatus().isOk();
    }

    private int externalCalls() {
        return ((Number) ((Map<?, ?>) get(PLATFORM_ADMIN, "/api/v1/accounting/exports/status").get("simulator")).get("externalCalls")).intValue();
    }

    private String circuitState() {
        return ((Map<?, ?>) get(PLATFORM_ADMIN, "/api/v1/accounting/exports/status").get("circuit")).get("state").toString();
    }

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        var spec = as(user).post().uri(uri);
        return (body == null ? spec : spec.body(body)).exchange().expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private Map<?, ?> get(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> content(Map<?, ?> page) {
        return (List<Map<?, ?>>) page.get("content");
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
