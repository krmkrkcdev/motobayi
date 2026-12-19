package com.motobayi.service;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.util.LinkedMultiValueMap;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Aşama 4b: distribütör ön onayı, fotoğraflar (gerçek S3 uyumlu depo ile) ve servis geçmişi.
 * EGE'nin politikası seed'de "ön onay + fotoğraf zorunlu" (V9201); Bornova yalnızca EGE ile çalışır.
 */
@IntegrationTest
class ApprovalAndPhotoIT {

    static final AtomicInteger SERIAL = new AtomicInteger(950_000);
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1, 2, 3};

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcClient jdbc;

    @Nested
    class DistributorApproval {

        @Test
        void warrantyWorkOrderWaitsForDistributorThenCustomer() {
            Map<?, ?> wo = workOrderWithLine("WARRANTY");
            String id = id(wo);
            uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            wo = act(id, "request-approval", wo, "Ön amortisör yağ kaçırıyor", 200);
            assertThat(wo.get("status")).isEqualTo("AWAITING_DISTRIBUTOR_APPROVAL");

            // Bayi distribütör kararını atlayamaz.
            as(BORNOVA_OWNER).post().uri(wo("/" + id + "/actions/customer-approval"))
                    .body(Map.of("version", version(wo), "text", "Müşteri")).exchange()
                    .expectStatus().isEqualTo(422);

            wo = review(EGE_ADMIN, id, wo, true, "Garanti kapsamında", 200);
            assertThat(wo.get("status")).isEqualTo("AWAITING_CUSTOMER_APPROVAL");
            Map<?, ?> review = (Map<?, ?>) wo.get("distributorReview");
            assertThat(review.get("approved")).isEqualTo(true);
            assertThat(review.get("reviewerName")).isEqualTo("Elif Şahin");

            wo = act(id, "customer-approval", wo, "Müşteri, yüz yüze", 200);
            assertThat(wo.get("status")).isEqualTo("IN_PROGRESS");
        }

        @Test
        void paidOnlyWorkOrderSkipsDistributor() {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            uploadPhoto(BORNOVA_OWNER, id(wo), JPEG, 201);
            wo = act(id(wo), "request-approval", wo, "Periyodik bakım", 200);
            assertThat(wo.get("status")).isEqualTo("AWAITING_CUSTOMER_APPROVAL");
            assertThat(wo.get("needsDistributorApproval")).isEqualTo(false);
        }

        @Test
        void rejectionNeedsReasonAndReturnsToDiagnosis() {
            Map<?, ?> wo = workOrderWithLine("WARRANTY");
            String id = id(wo);
            uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            wo = act(id, "request-approval", wo, "Teşhis", 200);

            as(EGE_ADMIN).post().uri(wo("/" + id + "/distributor-review"))
                    .body(Map.of("version", version(wo), "approved", false)).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.reject-reason-required");

            wo = review(EGE_ADMIN, id, wo, false, "Fotoğrafta hasar görünmüyor", 200);
            assertThat(wo.get("status")).isEqualTo("DIAGNOSIS");
            assertThat(((Map<?, ?>) wo.get("distributorReview")).get("note")).isEqualTo("Fotoğrafta hasar görünmüyor");
        }

        @Test
        void onlyTheBrandsDistributorDecides() {
            Map<?, ?> wo = workOrderWithLine("WARRANTY");
            String id = id(wo);
            uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            wo = act(id, "request-approval", wo, "Teşhis", 200);
            Map<String, Object> body = Map.of("version", version(wo), "approved", true);

            // Bayinin APPROVE yetkisi yok; başka distribütör iş emrini göremez.
            as(BORNOVA_OWNER).post().uri(wo("/" + id + "/distributor-review")).body(body).exchange().expectStatus().isEqualTo(403);
            as(ANADOLU_ADMIN).post().uri(wo("/" + id + "/distributor-review")).body(body).exchange().expectStatus().isEqualTo(403);
            as(ANADOLU_ADMIN).get().uri(wo("/" + id + "/photos")).exchange().expectStatus().isEqualTo(403);
        }
    }

    @Nested
    class Photos {

        @Test
        void requiredPhotoIsStoredAndServedThroughShortLivedUrl() throws Exception {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            String id = id(wo);
            as(BORNOVA_OWNER).post().uri(wo("/" + id + "/actions/request-approval"))
                    .body(Map.of("version", version(wo), "text", "Teşhis")).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.photo-required");

            Map<?, ?> photo = uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            assertThat(photo.get("contentType")).isEqualTo("image/jpeg");
            assertThat(photo.get("uploadedByName")).isEqualTo("Can Koç");

            // Distribütör de görür (garanti kanıtı); adres depoya doğrudan gider ve imzalıdır.
            List<Map<?, ?>> seen = list(EGE_ADMIN, wo("/" + id + "/photos"));
            assertThat(seen).hasSize(1);
            String url = seen.getFirst().get("url").toString();
            assertThat(url).contains("X-Amz-Signature=").contains("X-Amz-Expires=600");
            HttpResponse<byte[]> download = HttpClient.newHttpClient()
                    .send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
            assertThat(download.statusCode()).isEqualTo(200);
            assertThat(download.body()).isEqualTo(JPEG);

            HttpResponse<byte[]> tampered = HttpClient.newHttpClient()
                    .send(HttpRequest.newBuilder(URI.create(url.replace("X-Amz-Expires=600", "X-Amz-Expires=99999"))).build(),
                            HttpResponse.BodyHandlers.ofByteArray());
            assertThat(tampered.statusCode()).isEqualTo(403);
        }

        @Test
        void nonImageIsRejectedWhateverItsNameOrType() {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            Map<?, ?> error = uploadPhoto(BORNOVA_OWNER, id(wo), "<script>alert(1)</script>".getBytes(), 422);
            assertThat(error.get("code")).isEqualTo("photo.unsupported-format");
        }

        @Test
        void photosAreLockedOnceSubmittedAndOnlyTheDealerAdds() {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            String id = id(wo);
            Map<?, ?> photo = uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            uploadPhoto(EGE_ADMIN, id, JPEG, 403);
            act(id, "request-approval", wo, "Teşhis", 200);

            as(BORNOVA_OWNER).delete().uri(wo("/" + id + "/photos/" + photo.get("id"))).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.photo-locked");
            // Ek fotoğraf hâlâ eklenebilir (iş sırasında çekilenler).
            uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
        }

        @Test
        void photoCanBeRemovedWhileDiagnosing() {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            String id = id(wo);
            Map<?, ?> photo = uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            as(BORNOVA_OWNER).delete().uri(wo("/" + id + "/photos/" + photo.get("id"))).exchange().expectStatus().isNoContent();
            assertThat(list(BORNOVA_OWNER, wo("/" + id + "/photos"))).isEmpty();
        }
    }

    @Nested
    class History {

        @Test
        void historyIsSharedAcrossTheBrandsDealersWithoutPricesOrCustomer() {
            Map<?, ?> wo = workOrderWithLine("CUSTOMER");
            String id = id(wo);
            UUID vehicle = uuid(((Map<?, ?>) wo.get("vehicle")).get("id"));
            uploadPhoto(BORNOVA_OWNER, id, JPEG, 201);
            wo = act(id, "request-approval", wo, "Bakım", 200);
            wo = act(id, "customer-approval", wo, "Müşteri", 200);
            wo = act(id, "complete", wo, null, 200);

            // Kadıköy de EGE ile çalışır: Bornova'nın yaptığı işi görür, ama fiyatı ve müşteriyi görmez.
            List<Map<?, ?>> history = list(KADIKOY_OWNER, "/api/v1/service/vehicles/" + vehicle + "/history");
            assertThat(history).hasSize(1);
            Map<?, ?> entry = history.getFirst();
            assertThat(entry.get("dealerName")).isEqualTo("Bornova Moto");
            assertThat(entry.get("ownDealer")).isEqualTo(false);
            assertThat(entry.get("workOrderId")).isNull();
            assertThat(entry.get("km")).isEqualTo(2_000);
            @SuppressWarnings("unchecked")
            Map<?, ?> line = ((List<Map<?, ?>>) entry.get("lines")).getFirst();
            assertThat(line.keySet().stream().map(Object::toString)).doesNotContain("unitPrice", "cost").contains("code", "name", "warranty");
            assertThat(entry.keySet().stream().map(Object::toString)).doesNotContain("customer", "customerName", "total");

            assertThat(list(BORNOVA_OWNER, "/api/v1/service/vehicles/" + vehicle + "/history").getFirst().get("ownDealer"))
                    .isEqualTo(true);
            assertThat(list(EGE_ADMIN, "/api/v1/service/vehicles/" + vehicle + "/history")).hasSize(1);
            // Başka markanın distribütörü bu aracı hiç göremez.
            as(ANADOLU_ADMIN).get().uri("/api/v1/service/vehicles/" + vehicle + "/history").exchange().expectStatus().isNotFound();
        }

        @Test
        void seededHistoryIsNewestFirst() {
            // Seed'de (V9401) geçmişi olan bir EGE aracı; Kadıköy EGE ile çalıştığı için görür.
            UUID vehicle = jdbc.sql("""
                            select vehicle_id from work_order where distributor_id = :ege and number like 'IE-____-9%'
                            group by vehicle_id having count(*) > 1 order by vehicle_id limit 1""")
                    .param("ege", ORG_EGE).query(UUID.class).single();
            List<Map<?, ?>> history = list(KADIKOY_OWNER, "/api/v1/service/vehicles/" + vehicle + "/history");
            assertThat(history).hasSizeGreaterThan(1);
            assertThat(history).extracting(e -> ((Number) e.get("km")).intValue())
                    .isSortedAccordingTo(java.util.Comparator.reverseOrder());
        }
    }

    // --- yardımcılar ---

    private Map<?, ?> workOrderWithLine(String payer) {
        Map<?, ?> vehicle = post(BORNOVA_OWNER, "/api/v1/service/vehicles", Map.of("vin", "NRZ" + "R250S0TB%06d".formatted(SERIAL.incrementAndGet()),
                "modelId", ruzgarModel(), "warrantyStart", LocalDate.now().minusMonths(2).toString(), "km", 2_000, "plate", "35TST42"), 201);
        Map<?, ?> customer = content(get(BORNOVA_OWNER, "/api/v1/service/customers?size=1")).getFirst();
        Map<?, ?> wo = post(BORNOVA_OWNER, wo(""), Map.of("vehicleId", vehicle.get("id"), "customerId", customer.get("id"),
                "warehouseId", bornovaMainWarehouse(), "km", 2_000, "complaint", "Kontrol"), 201);
        assertThat(((Map<?, ?>) wo.get("rules")).get("photoPolicy")).isEqualTo("REQUIRED");
        return post(BORNOVA_OWNER, wo("/" + id(wo) + "/labor-lines"),
                Map.of("version", version(wo), "operationId", laborOperation(), "payer", payer), 200);
    }

    private UUID ruzgarModel() {
        return uuid(list(BORNOVA_OWNER, "/api/v1/service/vehicle-models").getFirst().get("id"));
    }

    private UUID laborOperation() {
        return list(BORNOVA_OWNER, "/api/v1/catalog/labor-operations?distributorId=" + ORG_EGE + "&modelId=" + ruzgarModel()).stream()
                .filter(o -> Boolean.TRUE.equals(o.get("active"))).map(o -> uuid(o.get("id"))).findFirst().orElseThrow();
    }

    private UUID bornovaMainWarehouse() {
        return list(BORNOVA_OWNER, "/api/v1/inventory/warehouses?organizationId=" + ORG_BORNOVA).stream()
                .filter(w -> "ANA".equals(w.get("code"))).map(w -> uuid(w.get("id"))).findFirst().orElseThrow();
    }

    private Map<?, ?> uploadPhoto(UUID user, String workOrderId, byte[] content, int status) {
        var parts = new LinkedMultiValueMap<String, Object>();
        parts.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return "photo.jpg";
            }
        });
        return as(user).post().uri(wo("/" + workOrderId + "/photos")).contentType(MediaType.MULTIPART_FORM_DATA).body(parts)
                .exchange().expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private Map<?, ?> review(UUID user, String id, Map<?, ?> wo, boolean approved, String note, int status) {
        return post(user, wo("/" + id + "/distributor-review"), Map.of("version", version(wo), "approved", approved, "note", note), status);
    }

    private Map<?, ?> act(String id, String action, Map<?, ?> wo, String text, int status) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version(wo));
        if (text != null) {
            body.put("text", text);
        }
        return post(BORNOVA_OWNER, wo("/" + id + "/actions/" + action), body, status);
    }

    private static String wo(String path) {
        return "/api/v1/service/work-orders" + path;
    }

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        return as(user).post().uri(uri).body(body).exchange().expectStatus().isEqualTo(status)
                .returnResult(Map.class).getResponseBody();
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

    private static String id(Map<?, ?> wo) {
        return wo.get("id").toString();
    }

    private static long version(Map<?, ?> wo) {
        return ((Number) wo.get("version")).longValue();
    }

    private static UUID uuid(Object o) {
        return UUID.fromString(o.toString());
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
