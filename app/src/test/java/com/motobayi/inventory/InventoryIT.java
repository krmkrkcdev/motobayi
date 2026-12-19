package com.motobayi.inventory;

import com.motobayi.inventory.api.ConsumedStock;
import com.motobayi.inventory.api.StockReservations;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Stok modülü uçtan uca. Sentetik açılış stoğu (V9300) üzerinde çalışır; testler birbirini etkilemesin diye
 * her test farklı depo/parça kullanır ya da sonucu "önce/sonra farkı" ile doğrular.
 */
@IntegrationTest
class InventoryIT {

    @Autowired
    RestTestClient http;

    @Autowired
    StockReservations reservations;

    @Nested
    class Visibility {

        @Test
        void dealerSeesOwnWarehousesWithCost() {
            List<Map<?, ?>> whs = list(KADIKOY_OWNER, "/api/v1/inventory/warehouses?organizationId=" + ORG_KADIKOY);
            assertThat(whs.stream().map(w -> w.get("code").toString()).toList()).containsExactlyInAnyOrder("ANA", "ATASEHIR");

            Map<?, ?> page = get(KADIKOY_OWNER, "/api/v1/inventory/warehouses/" + warehouse(ORG_KADIKOY, "ANA") + "/stock?onlyInStock=true&size=5");
            assertThat(content(page)).isNotEmpty().allSatisfy(r -> assertThat(r.get("value")).isNotNull());
        }

        @Test
        void distributorSeesOnlyItsOwnPartsAndNoCostAtDealer() {
            UUID kadikoyMain = warehouse(ORG_KADIKOY, "ANA");
            long ownerTotal = total(get(KADIKOY_OWNER, "/api/v1/inventory/warehouses/" + kadikoyMain + "/stock?size=1"));
            Map<?, ?> page = get(ANADOLU_ADMIN, "/api/v1/inventory/warehouses/" + kadikoyMain + "/stock?size=100");

            // Kadıköy hem ANADOLU hem EGE ile çalışıyor; ANADOLU yalnızca kendi parçalarını görmeli.
            assertThat(total(page)).isBetween(1L, ownerTotal - 1);
            assertThat(content(page)).allSatisfy(r -> {
                assertThat(r.get("value")).isNull();
                assertThat(((Map<?, ?>) r.get("part")).get("code").toString()).doesNotStartWith("RU-");
            });
        }

        @Test
        void unrelatedDealerCannotSeeStock() {
            as(BORNOVA_OWNER).get().uri("/api/v1/inventory/warehouses/" + warehouse(ORG_KADIKOY, "ANA") + "/stock").exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("inventory.not-visible");
        }

        @Test
        void criticalStockIsFilteredByDistributor() {
            List<Map<?, ?>> own = list(KADIKOY_OWNER, "/api/v1/inventory/critical-stock");
            List<Map<?, ?>> anadolu = list(ANADOLU_ADMIN, "/api/v1/inventory/critical-stock?dealerId=" + ORG_KADIKOY);

            assertThat(own).isNotEmpty().allSatisfy(r ->
                    assertThat(((Number) r.get("onHand")).intValue()).isLessThan(((Number) r.get("minimum")).intValue()));
            assertThat(anadolu.size()).isLessThanOrEqualTo(own.size());
        }
    }

    @Nested
    class Transfers {

        @Test
        void sameOrganizationTransferMovesStockAndCarriesFifoCost() {
            UUID from = warehouse(ORG_KADIKOY, "ANA");
            UUID to = warehouse(ORG_KADIKOY, "ATASEHIR");
            Map<?, ?> row = firstInStock(KADIKOY_OWNER, from, 2);
            UUID part = partId(row);
            int toBefore = onHand(KADIKOY_OWNER, to, part);

            Map<?, ?> t = post(KADIKOY_WAREHOUSE, "/api/v1/inventory/transfers", transfer(from, to, part, 2, null), 201);

            assertThat(t.get("status")).isEqualTo("COMPLETED");
            assertThat(t.get("number").toString()).matches("TR-\\d{4}-\\d{6}");
            assertThat(onHand(KADIKOY_OWNER, from, part)).isEqualTo(((Number) row.get("onHand")).intValue() - 2);
            assertThat(onHand(KADIKOY_OWNER, to, part)).isEqualTo(toBefore + 2);

            // Çıkışın FIFO maliyeti, girişin maliyetine eşit (şirket içinde değer yaratılmaz/kaybolmaz).
            BigDecimal out = movementCost(from, part, "TRANSFER_OUT");
            BigDecimal in = movementCost(to, part, "TRANSFER_IN");
            assertThat(in).isEqualByComparingTo(out);
        }

        @Test
        void shippingToAnotherOrganizationNeedsApproval() {
            UUID from = warehouse(ORG_KADIKOY, "ANA");
            UUID part = partId(firstInStock(KADIKOY_OWNER, from, 1));
            as(KADIKOY_WAREHOUSE).post().uri("/api/v1/inventory/transfers")
                    .body(transfer(from, warehouse(ORG_ANADOLU, "MERKEZ"), part, 1, null)).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("transfer.approval-required");
        }

        @Test
        void interOrganizationTransferIsInTransitUntilReceiverAccepts() {
            UUID central = warehouse(ORG_ANADOLU, "MERKEZ");
            UUID dealer = warehouse(ORG_KADIKOY, "ANA");
            Map<?, ?> row = firstInStock(ANADOLU_ADMIN, central, 3);
            UUID part = partId(row);
            int dealerBefore = onHand(KADIKOY_OWNER, dealer, part);

            Map<?, ?> t = post(ANADOLU_ADMIN, "/api/v1/inventory/transfers", transfer(central, dealer, part, 3, "150.00"), 201);
            String id = t.get("id").toString();
            assertThat(t.get("status")).isEqualTo("IN_TRANSIT");
            assertThat(new BigDecimal(t.get("totalPrice").toString())).isEqualByComparingTo("450.00");
            assertThat(onHand(KADIKOY_OWNER, dealer, part)).isEqualTo(dealerBefore);

            // Alıcı, gönderenin maliyetini göremez.
            Map<?, ?> seenByDealer = get(KADIKOY_OWNER, "/api/v1/inventory/transfers/" + id);
            assertThat(lines(seenByDealer).getFirst().get("cost")).isNull();

            as(ANADOLU_ADMIN).post().uri("/api/v1/inventory/transfers/" + id + "/receive").exchange()
                    .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("transfer.not-receiver");

            Map<?, ?> received = post(KADIKOY_OWNER, "/api/v1/inventory/transfers/" + id + "/receive", null, 200);
            assertThat(received.get("status")).isEqualTo("RECEIVED");
            assertThat(onHand(KADIKOY_OWNER, dealer, part)).isEqualTo(dealerBefore + 3);
            assertThat(movementCost(dealer, part, "TRANSFER_IN")).isEqualByComparingTo("450.00");

            as(KADIKOY_OWNER).post().uri("/api/v1/inventory/transfers/" + id + "/receive").exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("transfer.not-in-transit");
        }

        @Test
        void cancelledShipmentReturnsToSenderWithOriginalCost() {
            UUID central = warehouse(ORG_EGE, "MERKEZ");
            Map<?, ?> row = firstInStock(EGE_ADMIN, central, 4);
            UUID part = partId(row);
            int before = ((Number) row.get("onHand")).intValue();

            Map<?, ?> t = post(EGE_ADMIN, "/api/v1/inventory/transfers", transfer(central, warehouse(ORG_BORNOVA, "ANA"), part, 4, null), 201);
            assertThat(onHand(EGE_ADMIN, central, part)).isEqualTo(before - 4);

            post(EGE_ADMIN, "/api/v1/inventory/transfers/" + t.get("id") + "/cancel", null, 200);

            assertThat(onHand(EGE_ADMIN, central, part)).isEqualTo(before);
            assertThat(movementCost(central, part, "TRANSFER_RETURN")).isEqualByComparingTo(movementCost(central, part, "TRANSFER_OUT"));
        }

        @Test
        void transferOutsideDistributorNetworkIsRejected() {
            UUID central = warehouse(ORG_ANADOLU, "MERKEZ");
            UUID part = partId(firstInStock(ANADOLU_ADMIN, central, 1));
            // Bornova yalnızca EGE ile çalışıyor; ANADOLU parçası ona satılamaz.
            as(ANADOLU_ADMIN).post().uri("/api/v1/inventory/transfers")
                    .body(transfer(central, warehouse(ORG_BORNOVA, "ANA"), part, 1, null)).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("transfer.outside-network");
        }

        @Test
        void cannotShipMoreThanAvailable() {
            UUID from = warehouse(ORG_KADIKOY, "ANA");
            Map<?, ?> row = firstInStock(KADIKOY_OWNER, from, 1);
            int tooMany = ((Number) row.get("available")).intValue() + 1;
            as(KADIKOY_OWNER).post().uri("/api/v1/inventory/transfers")
                    .body(transfer(from, warehouse(ORG_KADIKOY, "ATASEHIR"), partId(row), tooMany, null)).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("inventory.insufficient-stock");
        }
    }

    @Nested
    class NewWarehouse {

        @Test
        void distributorOpensWarehouseAndReceivesIntoIt() {
            Map<?, ?> wh = post(ANADOLU_ADMIN, "/api/v1/inventory/warehouses", Map.of("code", " test-depo ", "name", " Test deposu "), 201);
            UUID id = UUID.fromString(wh.get("id").toString());
            assertThat(wh.get("organizationId")).isEqualTo(ORG_ANADOLU.toString());
            assertThat(wh.get("code")).isEqualTo("TEST-DEPO");
            assertThat(wh.get("name")).isEqualTo("Test deposu");
            assertThat(warehouse(ORG_ANADOLU, "TEST-DEPO")).isEqualTo(id);

            UUID part = partId(firstInStock(ANADOLU_ADMIN, warehouse(ORG_ANADOLU, "MERKEZ"), 1));
            as(ANADOLU_ADMIN).post().uri("/api/v1/inventory/receipts")
                    .body(Map.of("warehouseId", id, "lines", List.of(Map.of("partId", part, "quantity", 4, "unitCost", "25.00"))))
                    .exchange().expectStatus().isNoContent();
            assertThat(onHand(ANADOLU_ADMIN, id, part)).isEqualTo(4);
        }

        /** Kod organizasyon içinde tekildir: aynı kodu başka bir organizasyon da kullanabilir. */
        @Test
        void codeIsUniquePerOrganization() {
            Map<String, String> body = Map.of("code", "ORTAK-KOD", "name", "Şube");
            post(BORNOVA_OWNER, "/api/v1/inventory/warehouses", body, 201);
            post(EGE_ADMIN, "/api/v1/inventory/warehouses", body, 201);

            as(BORNOVA_OWNER).post().uri("/api/v1/inventory/warehouses").body(body).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("warehouse.code-taken");
        }

        @Test
        void platformAndUsersWithoutStockEditCannotOpenWarehouse() {
            Map<String, String> body = Map.of("code", "YETKISIZ", "name", "Yetkisiz");
            as(PLATFORM_ADMIN).post().uri("/api/v1/inventory/warehouses").body(body).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("inventory.not-owner");
            as(KADIKOY_TECHNICIAN).post().uri("/api/v1/inventory/warehouses").body(body).exchange()
                    .expectStatus().isForbidden();
        }
    }

    @Nested
    class ReceiptsAndMinimums {

        @Test
        void distributorReceivesIntoCentralWarehouse() {
            UUID central = warehouse(ORG_ANADOLU, "MERKEZ");
            Map<?, ?> row = firstInStock(ANADOLU_ADMIN, central, 1);
            UUID part = partId(row);
            int before = ((Number) row.get("onHand")).intValue();

            as(ANADOLU_ADMIN).post().uri("/api/v1/inventory/receipts")
                    .body(Map.of("warehouseId", central, "documentNo", "IRS-1", "lines",
                            List.of(Map.of("partId", part, "quantity", 10, "unitCost", "99.90"))))
                    .exchange().expectStatus().isNoContent();

            assertThat(onHand(ANADOLU_ADMIN, central, part)).isEqualTo(before + 10);
            assertThat(movementCost(central, part, "RECEIPT")).isEqualByComparingTo("999.00");
        }

        @Test
        void dealerCannotRecordSupplierReceipt() {
            UUID wh = warehouse(ORG_KADIKOY, "ANA");
            as(KADIKOY_OWNER).post().uri("/api/v1/inventory/receipts")
                    .body(Map.of("warehouseId", wh, "lines", List.of(Map.of("partId", partId(firstInStock(KADIKOY_OWNER, wh, 1)),
                            "quantity", 1, "unitCost", "1"))))
                    .exchange().expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("inventory.distributor-only");
        }

        @Test
        void minimumStockOnlyForLinkedDealers() {
            UUID part = partId(firstInStock(ANADOLU_ADMIN, warehouse(ORG_ANADOLU, "MERKEZ"), 1));
            as(ANADOLU_ADMIN).put().uri("/api/v1/inventory/minimum-stock")
                    .body(Map.of("dealerId", ORG_BORNOVA, "partId", part, "quantity", 5)).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("inventory.dealer-not-linked");
            as(ANADOLU_ADMIN).put().uri("/api/v1/inventory/minimum-stock")
                    .body(Map.of("dealerId", ORG_CANKAYA, "partId", part, "quantity", 5)).exchange()
                    .expectStatus().isNoContent();
        }
    }

    @Nested
    class Reservations {

        /**
         * Aynı parçanın son adetleri için 15 eşzamanlı rezervasyon: satır kilidi sayesinde tam olarak
         * kullanılabilir adet kadarı başarılı olur, stok asla eksiye düşmez.
         */
        @Test
        void concurrentReservationsNeverOversell() throws Exception {
            UUID wh = warehouse(ORG_CANKAYA, "ANA");
            Map<?, ?> row = firstInStock(ANADOLU_ADMIN, wh, 2);
            UUID part = partId(row);
            int available = ((Number) row.get("available")).intValue();
            int attempts = available + 5;

            ExecutorService pool = Executors.newFixedThreadPool(8);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger succeeded = new AtomicInteger();
            AtomicInteger rejected = new AtomicInteger();
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        reservations.reserve(wh, part, 1, "TEST", UUID.randomUUID());
                        succeeded.incrementAndGet();
                    } catch (DomainException e) {
                        rejected.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get();
            }
            pool.shutdown();

            assertThat(succeeded.get()).isEqualTo(available);
            assertThat(rejected.get()).isEqualTo(5);
            Map<?, ?> after = stockRow(ANADOLU_ADMIN, wh, part);
            assertThat(((Number) after.get("available")).intValue()).isZero();
            assertThat(((Number) after.get("onHand")).intValue()).isEqualTo(((Number) row.get("onHand")).intValue());
        }

        @Test
        void consumeIssuesReservedStockAtFifoCostAndReleaseFreesIt() {
            UUID wh = warehouse(ORG_KADIKOY, "ATASEHIR");
            Map<?, ?> row = firstInStock(KADIKOY_OWNER, wh, 2);
            UUID part = partId(row);
            int onHand = ((Number) row.get("onHand")).intValue();

            UUID kept = reservations.reserve(wh, part, 1, "WORK_ORDER", UUID.randomUUID());
            UUID dropped = reservations.reserve(wh, part, 1, "WORK_ORDER", UUID.randomUUID());
            reservations.release(dropped);
            ConsumedStock consumed = reservations.consume(kept, KADIKOY_OWNER, "IE-TEST");

            assertThat(consumed.totalCost().isNegative()).isFalse();
            Map<?, ?> after = stockRow(KADIKOY_OWNER, wh, part);
            assertThat(((Number) after.get("onHand")).intValue()).isEqualTo(onHand - 1);
            assertThat(((Number) after.get("reserved")).intValue()).isEqualTo(((Number) row.get("reserved")).intValue());
        }
    }

    // --- yardımcılar ---

    private UUID warehouse(UUID organizationId, String code) {
        return list(PLATFORM_ADMIN, "/api/v1/inventory/warehouses?organizationId=" + organizationId).stream()
                .filter(w -> code.equals(w.get("code"))).map(w -> UUID.fromString(w.get("id").toString()))
                .findFirst().orElseThrow();
    }

    /** Kullanılabilir adedi en az {@code min} olan ilk satır (kod sırasıyla, deterministik). */
    private Map<?, ?> firstInStock(UUID user, UUID warehouseId, int min) {
        return content(get(user, "/api/v1/inventory/warehouses/" + warehouseId + "/stock?onlyInStock=true&size=100")).stream()
                .filter(r -> ((Number) r.get("available")).intValue() >= min)
                .findFirst().orElseThrow();
    }

    private Map<?, ?> stockRow(UUID user, UUID warehouseId, UUID partId) {
        String code = partCode(user, warehouseId, partId);
        return content(get(user, "/api/v1/inventory/warehouses/" + warehouseId + "/stock?q=" + code + "&size=100")).stream()
                .filter(r -> partId(r).equals(partId)).findFirst().orElse(null);
    }

    private String partCode(UUID user, UUID warehouseId, UUID partId) {
        Map<?, ?> part = as(user).get().uri("/api/v1/catalog/parts/" + partId).exchange().returnResult(Map.class).getResponseBody();
        return part.get("code").toString();
    }

    private int onHand(UUID user, UUID warehouseId, UUID partId) {
        Map<?, ?> row = stockRow(user, warehouseId, partId);
        return row == null ? 0 : ((Number) row.get("onHand")).intValue();
    }

    /** Depo + parça için verilen türdeki en son hareketin maliyeti (depo sahibi gözüyle). */
    private BigDecimal movementCost(UUID warehouseId, UUID partId, String type) {
        Map<?, ?> page = get(PLATFORM_ADMIN, "/api/v1/inventory/warehouses/" + warehouseId + "/movements?partId=" + partId + "&size=50");
        return content(page).stream().filter(m -> type.equals(m.get("type")))
                .map(m -> new BigDecimal(m.get("totalCost").toString())).findFirst().orElseThrow();
    }

    private static Map<String, Object> transfer(UUID from, UUID to, UUID part, int qty, String price) {
        Map<String, Object> line = new java.util.HashMap<>(Map.of("partId", part, "quantity", qty));
        if (price != null) {
            line.put("unitPrice", price);
        }
        return Map.of("fromWarehouseId", from, "toWarehouseId", to, "lines", List.of(line));
    }

    private static UUID partId(Map<?, ?> row) {
        return UUID.fromString(((Map<?, ?>) row.get("part")).get("id").toString());
    }

    private Map<?, ?> get(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private List<Map<?, ?>> list(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(List.class).getResponseBody();
    }

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        var spec = as(user).post().uri(uri);
        var exchange = body == null ? spec.exchange() : spec.body(body).exchange();
        return exchange.expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private static long total(Map<?, ?> page) {
        return ((Number) page.get("totalElements")).longValue();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> content(Map<?, ?> page) {
        return (List<Map<?, ?>>) page.get("content");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> lines(Map<?, ?> transfer) {
        return (List<Map<?, ?>>) transfer.get("lines");
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
