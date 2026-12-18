package com.motobayi.service;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * İş emri uçtan uca: araç kaydı, satırlar, stok rezervasyonu, durum akışı, garanti kontrolü, kiracı kuralları.
 * Her test kendi aracını kaydeder (benzersiz şasi no); sentetik stok ise önce/sonra farkıyla doğrulanır.
 */
@IntegrationTest
class WorkOrderIT {

    static final AtomicInteger SERIAL = new AtomicInteger(900_000);

    @Autowired
    RestTestClient http;

    @Nested
    class Flow {

        @Test
        void partIsReservedOnAddAndIssuedAtFifoCostOnCompletion() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            String id = wo.get("id").toString();
            UUID warehouse = uuid(wo.get("warehouseId"));
            Map<?, ?> stockRow = stockRowFitting(warehouse, 1);
            UUID part = partId(stockRow);

            wo = post("/api/v1/service/work-orders/" + id + "/labor-lines",
                    Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER"), 200);
            assertThat(wo.get("status")).isEqualTo("DIAGNOSIS");
            wo = post("/api/v1/service/work-orders/" + id + "/part-lines",
                    Map.of("version", version(wo), "partId", part, "quantity", 1, "payer", "CUSTOMER"), 200);
            assertThat(lines(wo).get(1).get("reserved")).isEqualTo(true);
            assertThat(reserved(warehouse, part)).isEqualTo(intOf(stockRow, "reserved") + 1);

            wo = act(id, "request-approval", wo, "Ön balatalar bitmiş", 200);
            wo = act(id, "customer-approval", wo, "Müşteri, telefonla", 200);
            assertThat(wo.get("status")).isEqualTo("IN_PROGRESS");
            wo = act(id, "complete", wo, null, 200);

            assertThat(wo.get("status")).isEqualTo("COMPLETED");
            assertThat(lines(wo).get(1).get("cost")).isNotNull();
            assertThat(wo.get("partsCost")).isNotNull();
            Map<?, ?> after = stockRow(warehouse, part);
            assertThat(intOf(after, "onHand")).isEqualTo(intOf(stockRow, "onHand") - 1);
            assertThat(intOf(after, "reserved")).isEqualTo(intOf(stockRow, "reserved"));

            wo = act(id, "deliver", wo, null, 200);
            assertThat(wo.get("status")).isEqualTo("DELIVERED");
        }

        @Test
        void missingStockWaitsForPartsAndCancelReleasesReservations() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            String id = wo.get("id").toString();
            UUID warehouse = uuid(wo.get("warehouseId"));
            Map<?, ?> row = stockRowFitting(warehouse, 1);
            UUID part = partId(row);
            int tooMany = intOf(row, "available") + 1;

            wo = post("/api/v1/service/work-orders/" + id + "/part-lines",
                    Map.of("version", version(wo), "partId", part, "quantity", tooMany, "payer", "CUSTOMER"), 200);
            assertThat(lines(wo).getFirst().get("reserved")).isEqualTo(false);

            wo = act(id, "request-approval", wo, "Parça değişimi", 200);
            wo = act(id, "customer-approval", wo, "Müşteri", 200);
            assertThat(wo.get("status")).isEqualTo("WAITING_PARTS");
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + id + "/actions/check-parts")
                    .body(Map.of("version", version(wo))).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.parts-still-missing");

            act(id, "cancel", wo, "Müşteri vazgeçti", 200);
            assertThat(reserved(warehouse, part)).isEqualTo(intOf(row, "reserved"));
        }

        @Test
        void linesAreLockedAfterApprovalRequestUntilRevised() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            String id = wo.get("id").toString();
            wo = post("/api/v1/service/work-orders/" + id + "/labor-lines",
                    Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER"), 200);
            wo = act(id, "request-approval", wo, "Teşhis", 200);

            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + id + "/labor-lines")
                    .body(Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER")).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.lines-locked");

            wo = act(id, "revise", wo, null, 200);
            assertThat(wo.get("status")).isEqualTo("DIAGNOSIS");
        }

        @Test
        void staleVersionIsRejected() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            String id = wo.get("id").toString();
            Map<String, Object> body = Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER");
            post("/api/v1/service/work-orders/" + id + "/labor-lines", body, 200);
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + id + "/labor-lines").body(body).exchange()
                    .expectStatus().isEqualTo(409);
        }

        @Test
        void kmCannotGoBackwards() {
            Map<?, ?> vehicle = registerKartal(LocalDate.now().minusMonths(3), 5_000);
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders")
                    .body(openBody(uuid(vehicle.get("id")), 4_000)).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("vehicle.km-decreased");
        }
    }

    @Nested
    class Rules {

        @Test
        void warrantyLineIsCheckedAgainstCatalogRules() {
            Map<?, ?> expired = openKartalWorkOrder(LocalDate.now().minusYears(6), 1_000);
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + expired.get("id") + "/labor-lines")
                    .body(Map.of("version", version(expired), "operationId", laborOperation(), "payer", "WARRANTY")).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.warranty-not-covered");

            Map<?, ?> fresh = openKartalWorkOrder(LocalDate.now().minusMonths(2), 1_000);
            Map<?, ?> wo = post("/api/v1/service/work-orders/" + fresh.get("id") + "/labor-lines",
                    Map.of("version", version(fresh), "operationId", laborOperation(), "payer", "WARRANTY"), 200);
            @SuppressWarnings("unchecked")
            Map<String, Object> byPayer = (Map<String, Object>) wo.get("totalsByPayer");
            assertThat(byPayer).containsOnlyKeys("WARRANTY");
        }

        @Test
        void partMustFitModelAndBelongToVehicleBrand() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            UUID otherModelPart = catalogPart(KADIKOY_OWNER, "KA-K400A");
            UUID otherBrandPart = catalogPart(KADIKOY_OWNER, "RU-");
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + wo.get("id") + "/part-lines")
                    .body(Map.of("version", version(wo), "partId", otherModelPart, "quantity", 1, "payer", "CUSTOMER")).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.part-not-fit");
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders/" + wo.get("id") + "/part-lines")
                    .body(Map.of("version", version(wo), "partId", otherBrandPart, "quantity", 1, "payer", "CUSTOMER")).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.part-other-brand");
        }

        @Test
        void laborVatRateComesFromDistributorPolicy() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            wo = post("/api/v1/service/work-orders/" + wo.get("id") + "/labor-lines",
                    Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER"), 200);
            assertThat(new BigDecimal(lines(wo).getFirst().get("vatRate").toString())).isEqualByComparingTo("20");
        }
    }

    @Nested
    class Tenancy {

        @Test
        void distributorSeesItsBrandsWorkOrdersWithoutCustomerData() {
            Map<?, ?> wo = openKartalWorkOrder(LocalDate.now().minusMonths(3), 1_000);
            String id = wo.get("id").toString();

            Map<?, ?> seen = as(ANADOLU_ADMIN).get().uri("/api/v1/service/work-orders/" + id).exchange()
                    .expectStatus().isOk().returnResult(Map.class).getResponseBody();
            assertThat(seen.get("customer")).isNull();
            as(EGE_ADMIN).get().uri("/api/v1/service/work-orders/" + id).exchange().expectStatus().isForbidden();
            as(BORNOVA_OWNER).get().uri("/api/v1/service/work-orders/" + id).exchange().expectStatus().isForbidden();

            as(ANADOLU_ADMIN).post().uri("/api/v1/service/work-orders/" + id + "/labor-lines")
                    .body(Map.of("version", version(wo), "operationId", laborOperation(), "payer", "CUSTOMER")).exchange()
                    .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("work-order.not-owner");
        }

        @Test
        void dealerCanOnlyServeBrandsOfItsDistributors() {
            UUID kartalModel = model(KADIKOY_OWNER, "K125N");
            as(BORNOVA_OWNER).post().uri("/api/v1/service/vehicles")
                    .body(vehicleBody(nextVin(), kartalModel, LocalDate.now().minusMonths(1), 0)).exchange()
                    .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("service.brand-not-served");

            Map<?, ?> kartal = registerKartal(LocalDate.now().minusMonths(1), 0);
            as(BORNOVA_OWNER).get().uri("/api/v1/service/vehicles/by-vin/" + kartal.get("vin")).exchange()
                    .expectStatus().isNotFound();
            as(KADIKOY_OWNER).post().uri("/api/v1/service/vehicles")
                    .body(vehicleBody(kartal.get("vin").toString(), kartalModel, LocalDate.now().minusMonths(1), 0)).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("vehicle.vin-taken");
        }

        @Test
        void customersBelongToTheirDealer() {
            Map<?, ?> bornovaCustomer = content(get(BORNOVA_OWNER, "/api/v1/service/customers?size=1")).getFirst();
            Map<?, ?> vehicle = registerKartal(LocalDate.now().minusMonths(1), 0);
            Map<String, Object> body = new HashMap<>(openBody(uuid(vehicle.get("id")), 0));
            body.put("customerId", bornovaCustomer.get("id"));
            as(KADIKOY_OWNER).post().uri("/api/v1/service/work-orders").body(body).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("work-order.invalid-customer");
        }
    }

    // --- yardımcılar ---

    private Map<?, ?> openKartalWorkOrder(LocalDate warrantyStart, int km) {
        Map<?, ?> vehicle = registerKartal(warrantyStart, km);
        return post("/api/v1/service/work-orders", openBody(uuid(vehicle.get("id")), km), 201);
    }

    private Map<String, Object> openBody(UUID vehicleId, int km) {
        Map<?, ?> customer = content(get(KADIKOY_OWNER, "/api/v1/service/customers?size=1")).getFirst();
        return Map.of("vehicleId", vehicleId, "customerId", customer.get("id"), "warehouseId", kadikoyMainWarehouse(),
                "km", km, "complaint", "Periyodik bakım");
    }

    private Map<?, ?> registerKartal(LocalDate warrantyStart, int km) {
        return post("/api/v1/service/vehicles", vehicleBody(nextVin(), model(KADIKOY_OWNER, "K125N"), warrantyStart, km), 201);
    }

    private static Map<String, Object> vehicleBody(String vin, UUID modelId, LocalDate warrantyStart, int km) {
        return Map.of("vin", vin, "modelId", modelId, "warrantyStart", warrantyStart.toString(), "km", km, "plate", "34TST" + (km % 1000 + 10));
    }

    private static String nextVin() {
        return "NKAK125N0TB%06d".formatted(SERIAL.incrementAndGet());
    }

    private UUID model(UUID user, String code) {
        return list(user, "/api/v1/service/vehicle-models").stream().filter(m -> code.equals(m.get("code")))
                .map(m -> uuid(m.get("id"))).findFirst().orElseThrow();
    }

    private UUID laborOperation() {
        UUID model = model(KADIKOY_OWNER, "K125N");
        return list(KADIKOY_OWNER, "/api/v1/catalog/labor-operations?distributorId=" + ORG_ANADOLU + "&modelId=" + model).stream()
                .filter(o -> Boolean.TRUE.equals(o.get("active"))).map(o -> uuid(o.get("id"))).findFirst().orElseThrow();
    }

    private UUID catalogPart(UUID user, String codePrefix) {
        return content(get(user, "/api/v1/catalog/parts?active=true&size=100&q=" + codePrefix)).stream()
                .filter(p -> p.get("code").toString().startsWith(codePrefix) && !Boolean.TRUE.equals(p.get("universal")))
                .map(p -> uuid(p.get("id"))).findFirst().orElseThrow();
    }

    private UUID kadikoyMainWarehouse() {
        return list(KADIKOY_OWNER, "/api/v1/inventory/warehouses?organizationId=" + ORG_KADIKOY).stream()
                .filter(w -> "ANA".equals(w.get("code"))).map(w -> uuid(w.get("id"))).findFirst().orElseThrow();
    }

    /** K125N'ye uyan (modele özel ya da evrensel ANADOLU sarf) ve stoğu olan bir satır. */
    private Map<?, ?> stockRowFitting(UUID warehouse, int min) {
        return content(get(KADIKOY_OWNER, "/api/v1/inventory/warehouses/" + warehouse + "/stock?onlyInStock=true&size=200")).stream()
                .filter(r -> {
                    String code = ((Map<?, ?>) r.get("part")).get("code").toString();
                    return code.startsWith("KA-K125N-") || code.startsWith("AN-SARF-");
                })
                .filter(r -> intOf(r, "available") >= min)
                .findFirst().orElseThrow();
    }

    private Map<?, ?> stockRow(UUID warehouse, UUID part) {
        return content(get(KADIKOY_OWNER, "/api/v1/inventory/warehouses/" + warehouse + "/stock?size=200")).stream()
                .filter(r -> partId(r).equals(part)).findFirst().orElseThrow();
    }

    private int reserved(UUID warehouse, UUID part) {
        return intOf(stockRow(warehouse, part), "reserved");
    }

    private Map<?, ?> act(String id, String action, Map<?, ?> wo, String text, int status) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version(wo));
        if (text != null) {
            body.put("text", text);
        }
        return post("/api/v1/service/work-orders/" + id + "/actions/" + action, body, status);
    }

    private Map<?, ?> post(String uri, Object body, int status) {
        return as(KADIKOY_OWNER).post().uri(uri).body(body).exchange().expectStatus().isEqualTo(status)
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

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> lines(Map<?, ?> wo) {
        return (List<Map<?, ?>>) wo.get("lines");
    }

    private static long version(Map<?, ?> wo) {
        return ((Number) wo.get("version")).longValue();
    }

    private static int intOf(Map<?, ?> m, String key) {
        return ((Number) m.get(key)).intValue();
    }

    private static UUID partId(Map<?, ?> row) {
        return uuid(((Map<?, ?>) row.get("part")).get("id"));
    }

    private static UUID uuid(Object o) {
        return UUID.fromString(o.toString());
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
