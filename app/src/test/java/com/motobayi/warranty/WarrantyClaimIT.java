package com.motobayi.warranty;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.StreamSupport;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Aşama 5: iş emri tamamlanınca olay outbox → Kafka → garanti modülü yolundan geçer ve taslak başvuru oluşur;
 * bayi gönderir, distribütör ek bilgi ister ya da satır satır karar verir. Kafka gerçek (Testcontainers).
 * Kadıköy ANADOLU ile çalışır; ANADOLU'nun politikası varsayılan (ön onay yok, başvuru süresi 30 gün).
 */
@IntegrationTest
class WarrantyClaimIT {

    static final AtomicInteger SERIAL = new AtomicInteger(970_000);
    static final String COMPLETED_TOPIC = "motobayi.service.work-order-completed";

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Autowired
    ConsumerFactory<String, String> consumers;

    @Nested
    class Drafting {

        @Test
        void completedWorkOrderWithWarrantyLinesBecomesDraftClaim() {
            Map<?, ?> wo = completedWorkOrder("WARRANTY", "CUSTOMER");
            Map<?, ?> claim = awaitClaimOf(wo);

            assertThat(claim.get("status")).isEqualTo("DRAFT");
            assertThat(claim.get("number").toString()).matches("GB-\\d{4}-\\d{6}");
            assertThat(claim.get("workOrderNumber")).isEqualTo(wo.get("number"));
            assertThat(claim.get("dealerName")).isEqualTo("Kadıköy Motor");
            // Yalnızca garanti satırı başvuruya girer; müşteri satırı girmez.
            assertThat(lines(claim)).hasSize(1);
            assertThat(lines(claim).getFirst().get("covered")).isEqualTo(true);
            assertThat(LocalDate.parse(claim.get("submitDeadline").toString())).isEqualTo(LocalDate.now().plusDays(30));
            assertThat(history(claim)).extracting(e -> String.valueOf(e.get("action"))).containsExactly("CREATED");
            // Olay outbox'tan çıkmış (yayınlandı olarak işaretlenmiş).
            assertThat(jdbc.sql("select count(*) from outbox_event where message_key = :id and published_at is not null")
                    .param("id", wo.get("id").toString()).query(Long.class).single()).isEqualTo(1);
        }

        @Test
        void workOrderWithoutWarrantyLinesCreatesNoClaim() {
            Map<?, ?> wo = completedWorkOrder("CUSTOMER");
            UUID eventId = outboxEventId(wo);
            // Olay işlendi (işlendi kaydı var) ama başvuru oluşmadı.
            await().atMost(15, TimeUnit.SECONDS).until(() -> processed(eventId));
            assertThat(claimsOf(wo)).isEmpty();
        }

        @Test
        void sameEventTwiceCreatesOneClaim() {
            Map<?, ?> wo = completedWorkOrder("WARRANTY");
            awaitClaimOf(wo);
            UUID eventId = outboxEventId(wo);
            String payload = jdbc.sql("select payload::text from outbox_event where id = :id").param("id", eventId)
                    .query(String.class).single();

            // Kafka "en az bir kez" teslim eder: aynı olay (aynı kimlik) ve aynı iş emri için yeni kimlikli bir olay daha.
            send(COMPLETED_TOPIC, wo.get("id").toString(), eventId, payload);
            UUID secondId = UUID.randomUUID();
            send(COMPLETED_TOPIC, wo.get("id").toString(), secondId, payload);

            await().atMost(15, TimeUnit.SECONDS).until(() -> processed(secondId));
            assertThat(claimsOf(wo)).hasSize(1);
        }

        @Test
        void brokenMessageGoesToDeadLetterTopicAfterRetries() {
            UUID eventId = UUID.randomUUID();
            send(COMPLETED_TOPIC, "bozuk", eventId, "{bu json değil");

            try (Consumer<String, String> dlt = consumers.createConsumer("test-dlt-" + eventId, null)) {
                dlt.subscribe(List.of(COMPLETED_TOPIC + "-dlt"));
                await().atMost(30, TimeUnit.SECONDS).until(() -> StreamSupport
                        .stream(dlt.poll(Duration.ofMillis(500)).spliterator(), false)
                        .anyMatch(r -> eventId.toString().equals(header(r.headers().lastHeader("event-id")))));
            }
            // Başarısız denemelerin "işlendi" kaydı transaction'la birlikte geri alındı.
            assertThat(processed(eventId)).isFalse();
        }
    }

    @Nested
    class DealerAndDistributor {

        @Test
        void fullRoundTripWithInfoRequestAndPartialApproval() {
            Map<?, ?> claim = awaitClaimOf(completedWorkOrder("WARRANTY", "WARRANTY"));
            String id = claim.get("id").toString();
            assertThat(lines(claim)).hasSize(2);

            // Taslağa distribütör karar veremez.
            post(ANADOLU_ADMIN, id, "request-info", text(claim, "Soru"), 422);

            claim = post(KADIKOY_OWNER, id, "submit", Map.of("version", version(claim), "note", "Müşteri şikâyeti tekrar etti"), 200);
            assertThat(claim.get("status")).isEqualTo("SUBMITTED");

            // Bayi karar veremez (yetkisi yok), başka distribütör göremez.
            post(KADIKOY_OWNER, id, "decision", decision(claim, "APPROVED", null, null, "APPROVED", null, null), 403);
            as(EGE_ADMIN).get().uri(claims("/" + id)).exchange().expectStatus().isEqualTo(403);
            as(BORNOVA_OWNER).get().uri(claims("/" + id)).exchange().expectStatus().isEqualTo(403);

            claim = post(ANADOLU_ADMIN, id, "request-info", text(claim, "Arıza kodunu ve km fotoğrafını ekleyin"), 200);
            assertThat(claim.get("status")).isEqualTo("INFO_REQUESTED");
            claim = post(KADIKOY_OWNER, id, "respond", text(claim, "Arıza kodu P0335, fotoğraf iş emrinde"), 200);
            assertThat(claim.get("status")).isEqualTo("SUBMITTED");

            // Kısmi onay: tutar talep edilenden küçük olmalı ve gerekçe zorunlu.
            double first = ((Number) lines(claim).getFirst().get("claimedNet")).doubleValue();
            double half = Math.floor(first * 50) / 100;   // yarısı, kuruşa aşağı yuvarlanmış
            post(ANADOLU_ADMIN, id, "decision", decision(claim, "PARTIAL", first, null, "APPROVED", null, null), 422);
            post(ANADOLU_ADMIN, id, "decision", decision(claim, "PARTIAL", half, "Süre fazla", "REJECTED", null, null), 422);

            claim = post(ANADOLU_ADMIN, id, "decision",
                    decision(claim, "PARTIAL", half, "Standart süre yarısı", "REJECTED", null, "Kullanıcı hatası"), 200);
            assertThat(claim.get("status")).isEqualTo("PARTIALLY_APPROVED");
            assertThat(((Number) claim.get("approvedNet")).doubleValue()).isEqualTo(half);
            assertThat(history(claim)).extracting(e -> String.valueOf(e.get("action")))
                    .containsExactly("CREATED", "SUBMITTED", "INFO_REQUESTED", "RESPONDED", "DECIDED");

            // Karar olayı outbox'a yazıldı (6. aşamada muhasebe dinleyecek).
            assertThat(jdbc.sql("select count(*) from outbox_event where topic = 'motobayi.warranty.claim-decided' and message_key = :id")
                    .param("id", id).query(Long.class).single()).isEqualTo(1);

            // Karar kesin.
            post(ANADOLU_ADMIN, id, "request-info", text(claim, "?"), 422);
        }

        @Test
        void draftCannotBeSubmittedAfterDeadline() {
            Map<?, ?> claim = awaitClaimOf(completedWorkOrder("WARRANTY"));
            String id = claim.get("id").toString();
            jdbc.sql("update warranty_claim set submit_deadline = current_date - 1 where id = :id").param("id", UUID.fromString(id)).update();

            Map<?, ?> fresh = get(KADIKOY_OWNER, claims("/" + id));
            assertThat(fresh.get("expired")).isEqualTo(true);
            as(KADIKOY_OWNER).post().uri(claims("/" + id + "/submit")).body(Map.of("version", version(fresh))).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("claim.deadline-passed");
        }

        @Test
        void listsAreScopedAndFilterable() {
            Map<?, ?> wo = completedWorkOrder("WARRANTY");
            Map<?, ?> claim = awaitClaimOf(wo);

            assertThat(content(get(KADIKOY_OWNER, claims("?status=DRAFT&q=" + claim.get("number"))))).hasSize(1);
            assertThat(content(get(ANADOLU_ADMIN, claims("?q=" + claim.get("number"))))).hasSize(1);
            assertThat(content(get(EGE_ADMIN, claims("?q=" + claim.get("number"))))).isEmpty();
            assertThat(content(get(BORNOVA_OWNER, claims("?q=" + claim.get("number"))))).isEmpty();
            assertThat(content(get(KADIKOY_OWNER, claims("?status=APPROVED&q=" + claim.get("number"))))).isEmpty();
        }
    }

    // --- yardımcılar ---

    /** Kadıköy'de yeni bir K125N (garantisi 3 ay önce başlamış) için iş emri: her ödeyen için bir işçilik satırı, sonra tamamla. */
    private Map<?, ?> completedWorkOrder(String... payers) {
        Map<?, ?> vehicle = post(KADIKOY_OWNER, "/api/v1/service/vehicles", Map.of("vin", "NKAK125N0TB%06d".formatted(SERIAL.incrementAndGet()),
                "modelId", model(), "warrantyStart", LocalDate.now().minusMonths(3).toString(), "km", 1_000, "plate", "34GRT" + (100 + SERIAL.get() % 900)), 201);
        Map<?, ?> customer = content(get(KADIKOY_OWNER, "/api/v1/service/customers?size=1")).getFirst();
        Map<?, ?> wo = post(KADIKOY_OWNER, "/api/v1/service/work-orders", Map.of("vehicleId", vehicle.get("id"),
                "customerId", customer.get("id"), "warehouseId", kadikoyMainWarehouse(), "km", 1_000, "complaint", "Motor sesi"), 201);
        String id = wo.get("id").toString();
        for (String payer : payers) {
            wo = post(KADIKOY_OWNER, "/api/v1/service/work-orders/" + id + "/labor-lines",
                    Map.of("version", version(wo), "operationId", laborOperation(), "payer", payer), 200);
        }
        wo = act(id, "request-approval", wo, "Eksantrik sensörü arızalı");
        wo = act(id, "customer-approval", wo, "Müşteri, telefonla");
        return act(id, "complete", wo, null);
    }

    private Map<?, ?> awaitClaimOf(Map<?, ?> wo) {
        await().atMost(15, TimeUnit.SECONDS).until(() -> !claimsOf(wo).isEmpty());
        return get(KADIKOY_OWNER, claims("/" + claimsOf(wo).getFirst().get("id")));
    }

    private List<Map<?, ?>> claimsOf(Map<?, ?> wo) {
        return content(get(KADIKOY_OWNER, claims("?workOrderId=" + wo.get("id"))));
    }

    private UUID outboxEventId(Map<?, ?> wo) {
        return jdbc.sql("select id from outbox_event where topic = :topic and message_key = :key")
                .param("topic", COMPLETED_TOPIC).param("key", wo.get("id").toString()).query(UUID.class).single();
    }

    private boolean processed(UUID eventId) {
        return jdbc.sql("select count(*) from processed_event where event_id = :id").param("id", eventId).query(Long.class).single() > 0;
    }

    private void send(String topic, String key, UUID eventId, String payload) {
        var record = new ProducerRecord<>(topic, key, payload);
        record.headers().add("event-id", eventId.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add("event-type", "WorkOrderCompleted".getBytes(StandardCharsets.UTF_8));
        kafka.send(record).join();
    }

    private static String header(org.apache.kafka.common.header.Header h) {
        return h == null ? null : new String(h.value(), StandardCharsets.UTF_8);
    }

    private static Map<String, Object> text(Map<?, ?> claim, String text) {
        return Map.of("version", version(claim), "text", text);
    }

    /** İki satırlı başvuru için karar gövdesi (ilk satır, ikinci satır). */
    private static Map<String, Object> decision(Map<?, ?> claim, String first, Double firstAmount, String firstNote,
                                                String second, Double secondAmount, String secondNote) {
        List<Map<?, ?>> lines = lines(claim);
        return Map.of("version", version(claim), "lines", List.of(
                line(lines.get(0), first, firstAmount, firstNote), line(lines.get(1), second, secondAmount, secondNote)));
    }

    private static Map<String, Object> line(Map<?, ?> line, String decision, Double amount, String note) {
        Map<String, Object> m = new HashMap<>();
        m.put("lineId", line.get("id"));
        m.put("decision", decision);
        if (amount != null) m.put("approvedAmount", amount);
        if (note != null) m.put("note", note);
        return m;
    }

    private UUID model() {
        return list(KADIKOY_OWNER, "/api/v1/service/vehicle-models").stream().filter(m -> "K125N".equals(m.get("code")))
                .map(m -> UUID.fromString(m.get("id").toString())).findFirst().orElseThrow();
    }

    private UUID laborOperation() {
        return list(KADIKOY_OWNER, "/api/v1/catalog/labor-operations?distributorId=" + ORG_ANADOLU + "&modelId=" + model()).stream()
                .filter(o -> Boolean.TRUE.equals(o.get("active"))).map(o -> UUID.fromString(o.get("id").toString())).findFirst().orElseThrow();
    }

    private UUID kadikoyMainWarehouse() {
        return list(KADIKOY_OWNER, "/api/v1/inventory/warehouses?organizationId=" + ORG_KADIKOY).stream()
                .filter(w -> "ANA".equals(w.get("code"))).map(w -> UUID.fromString(w.get("id").toString())).findFirst().orElseThrow();
    }

    private Map<?, ?> act(String id, String action, Map<?, ?> wo, String text) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version(wo));
        if (text != null) body.put("text", text);
        return post(KADIKOY_OWNER, "/api/v1/service/work-orders/" + id + "/actions/" + action, body, 200);
    }

    private static String claims(String suffix) {
        return "/api/v1/warranty/claims" + suffix;
    }

    private Map<?, ?> post(UUID user, String claimId, String action, Object body, int status) {
        return post(user, claims("/" + claimId + "/" + action), body, status);
    }

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        return as(user).post().uri(uri).body(body).exchange().expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private Map<?, ?> get(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private List<Map<?, ?>> list(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(List.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> content(Map<?, ?> page) {
        return (List<Map<?, ?>>) page.get("content");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> lines(Map<?, ?> claim) {
        return (List<Map<?, ?>>) claim.get("lines");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> history(Map<?, ?> claim) {
        return (List<Map<?, ?>>) claim.get("history");
    }

    private static long version(Map<?, ?> m) {
        return ((Number) m.get("version")).longValue();
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
