package com.motobayi.accounting;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Aşama 6a: olaylardan fatura taslağı, kesme, ayna fatura, iade, faturaya bağlı tahsilat/ödeme ve defter.
 * Kafka gerçek (Testcontainers). Testler aynı veritabanını paylaşır: bakiyeler mutlak değil, faturanın kendi hareketleri
 * üzerinden doğrulanır.
 */
@IntegrationTest
class AccountingIT {

    static final AtomicInteger SERIAL = new AtomicInteger(980_000);

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Nested
    class FromWorkOrder {

        @Test
        void customerLinesBecomeDraftThatIsIssuedAndCollected() {
            Map<?, ?> customer = post(KADIKOY_OWNER, "/api/v1/service/customers",
                    Map.of("fullName", "Muhasebe Test " + SERIAL.incrementAndGet(), "phone", "0532%07d".formatted(SERIAL.get())), 201);
            Map<?, ?> wo = completedWorkOrder(customer.get("id"), "CUSTOMER", "WARRANTY", "CUSTOMER");

            Map<?, ?> draft = awaitInvoice(KADIKOY_OWNER, wo.get("id"));
            assertThat(draft.get("status")).isEqualTo("DRAFT");
            assertThat(draft.get("number")).isNull();
            assertThat(draft.get("type")).isEqualTo("SALES");
            assertThat(draft.get("sourceType")).isEqualTo("WORK_ORDER");
            assertThat(draft.get("sourceNumber")).isEqualTo(wo.get("number"));
            assertThat(draft.get("counterpartyName")).isEqualTo(customer.get("fullName"));
            // Yalnızca müşteri ödeyenli iki satır faturaya girer; garanti satırı garanti başvurusuna gider.
            assertThat(lines(draft)).hasSize(2);

            // Olaydan gelen taslağın satırları değişmez, silinemez; vade değişebilir.
            String id = draft.get("id").toString();
            as(KADIKOY_OWNER).put().uri(inv("/" + id)).body(Map.of("version", version(draft), "paymentTermDays", 0,
                            "lines", List.of(Map.of("description", "X", "quantity", 1, "unitPrice", 1, "vatRate", 20)))).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("invoice.source-locked");
            as(KADIKOY_OWNER).delete().uri(inv("/" + id + "?version=" + version(draft))).exchange()
                    .expectStatus().isEqualTo(422);

            Map<?, ?> issued = post(KADIKOY_OWNER, inv("/" + id + "/issue"), Map.of("version", version(draft)), 200);
            assertThat(issued.get("status")).isEqualTo("ISSUED");
            assertThat(issued.get("number").toString()).matches("SF-\\d{4}-\\d{6}");
            assertThat(issued.get("issueDate")).isEqualTo(LocalDate.now().toString());
            assertThat(issued.get("paymentStatus")).isEqualTo("UNPAID");
            assertThat(issued.get("counterpartInvoiceId")).isNull();   // müşteri platformda değil: ayna yok
            BigDecimal gross = dec(issued, "gross");

            // Kesilen fatura bir daha kesilemez.
            as(KADIKOY_OWNER).post().uri(inv("/" + id + "/issue")).body(Map.of("version", version(issued))).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("invoice.not-draft");

            // Tahsilat: fazlası dağıtılamaz; tam tutar faturayı kapatır, carinin bakiyesi sıfırlanır.
            String accountId = issued.get("accountId").toString();
            as(KADIKOY_OWNER).post().uri("/api/v1/accounting/payments").body(payment("RECEIPT", accountId, gross.add(BigDecimal.ONE),
                    id, gross.add(BigDecimal.ONE))).exchange().expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("payment.over-allocation");
            Map<?, ?> receipt = post(KADIKOY_OWNER, "/api/v1/accounting/payments", payment("RECEIPT", accountId, gross, id, gross), 201);
            assertThat(receipt.get("number").toString()).matches("TH-\\d{4}-\\d{6}");

            Map<?, ?> paid = get(KADIKOY_OWNER, inv("/" + id));
            assertThat(paid.get("paymentStatus")).isEqualTo("PAID");
            assertThat(dec(paid, "open")).isEqualByComparingTo("0");
            assertThat(payments(paid)).hasSize(1);

            Map<?, ?> account = get(KADIKOY_OWNER, "/api/v1/accounting/accounts/" + accountId);
            assertThat(account.get("kind")).isEqualTo("CUSTOMER");
            assertThat(account.get("linked")).isEqualTo(true);
            assertThat(statement(account)).extracting(l -> String.valueOf(l.get("refNumber")))
                    .containsExactly(issued.get("number").toString(), receipt.get("number").toString());
            assertThat(dec(account, "balance")).isEqualByComparingTo("0");
            assertThat(new BigDecimal(statement(account).getFirst().get("balance").toString())).isEqualByComparingTo(gross);
        }

        @Test
        void sameEventTwiceCreatesOneDraft() {
            Map<?, ?> wo = completedWorkOrder(firstCustomer(), "CUSTOMER");
            awaitInvoice(KADIKOY_OWNER, wo.get("id"));
            String payload = jdbc.sql("select payload::text from outbox_event where topic = 'motobayi.service.work-order-completed' and message_key = :k")
                    .param("k", wo.get("id").toString()).query(String.class).single();
            UUID second = UUID.randomUUID();
            send("motobayi.service.work-order-completed", wo.get("id").toString(), second, payload);
            await().atMost(15, TimeUnit.SECONDS).until(() -> processed("accounting.work-order-invoice", second));
            assertThat(invoicesOf(KADIKOY_OWNER, wo.get("id"))).hasSize(1);
        }
    }

    @Nested
    class BetweenOrganizations {

        @Test
        void warrantyDecisionInvoiceMirrorsToDistributorAndReturnFollows() {
            Map<?, ?> claim = decidedClaim();
            Map<?, ?> draft = awaitInvoice(KADIKOY_OWNER, claim.get("id"));
            assertThat(draft.get("sourceType")).isEqualTo("WARRANTY_CLAIM");
            assertThat(draft.get("counterpartyName")).isEqualTo("Anadolu Moto Dağıtım A.Ş.");
            assertThat(draft.get("paymentTermDays")).isEqualTo(30);
            assertThat(dec(draft, "net")).isEqualByComparingTo(dec(claim, "approvedNet"));
            String id = draft.get("id").toString();

            // Distribütör bayinin taslağını göremez.
            as(ANADOLU_ADMIN).get().uri(inv("/" + id)).exchange().expectStatus().isForbidden();

            Map<?, ?> sale = post(KADIKOY_OWNER, inv("/" + id + "/issue"), Map.of("version", version(draft)), 200);
            String mirrorId = sale.get("counterpartInvoiceId").toString();

            // Ayna: distribütörün defterinde alış faturası, aynı tutar, karşı numara bayinin numarası.
            Map<?, ?> mirror = get(ANADOLU_ADMIN, inv("/" + mirrorId));
            assertThat(mirror.get("type")).isEqualTo("PURCHASE");
            assertThat(mirror.get("status")).isEqualTo("ISSUED");
            assertThat(mirror.get("mirror")).isEqualTo(true);
            assertThat(mirror.get("counterpartyName")).isEqualTo("Kadıköy Motor");
            assertThat(mirror.get("counterpartNumber")).isEqualTo(sale.get("number"));
            assertThat(dec(mirror, "gross")).isEqualByComparingTo(dec(sale, "gross"));
            as(KADIKOY_OWNER).get().uri(inv("/" + mirrorId)).exchange().expectStatus().isForbidden();
            // Distribütör ayna faturayı kesemez/değiştiremez (zaten kesilmiş), başka distribütör göremez.
            as(EGE_ADMIN).get().uri(inv("/" + mirrorId)).exchange().expectStatus().isForbidden();

            // Distribütör yarısını öder (kendi alış faturasına).
            BigDecimal half = dec(mirror, "gross").divide(BigDecimal.TWO, 2, java.math.RoundingMode.DOWN);
            post(ANADOLU_ADMIN, "/api/v1/accounting/payments", payment("DISBURSEMENT", mirror.get("accountId").toString(), half, mirrorId, half), 201);
            assertThat(get(ANADOLU_ADMIN, inv("/" + mirrorId)).get("paymentStatus")).isEqualTo("PARTIAL");
            // Tahsilat satış faturasına dağıtılır, alış faturasına değil.
            as(ANADOLU_ADMIN).post().uri("/api/v1/accounting/payments")
                    .body(payment("RECEIPT", mirror.get("accountId").toString(), BigDecimal.TEN, mirrorId, BigDecimal.TEN)).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("payment.invoice-mismatch");

            // Bayi ilk satırı iade eder: iade faturası ve distribütörde aynası; iki taraftaki eş faturanın açığı düşer.
            Map<?, ?> fresh = get(KADIKOY_OWNER, inv("/" + id));
            Map<?, ?> firstLine = lines(fresh).getFirst();
            Map<?, ?> ret = post(KADIKOY_OWNER, inv("/" + id + "/returns"), Map.of("version", version(fresh), "note", "Onay geri çekildi",
                    "lines", List.of(Map.of("lineId", firstLine.get("id"), "quantity", 1))), 201);
            assertThat(ret.get("type")).isEqualTo("SALES_RETURN");
            assertThat(ret.get("number").toString()).matches("SIF-\\d{4}-\\d{6}");
            assertThat(ret.get("originalNumber")).isEqualTo(sale.get("number"));
            assertThat(dec(ret, "gross")).isEqualByComparingTo(dec(firstLine, "gross"));

            Map<?, ?> mirrorReturn = get(ANADOLU_ADMIN, inv("/" + ret.get("counterpartInvoiceId")));
            assertThat(mirrorReturn.get("type")).isEqualTo("PURCHASE_RETURN");
            assertThat(mirrorReturn.get("originalInvoiceId")).isEqualTo(mirrorId);

            Map<?, ?> saleAfter = get(KADIKOY_OWNER, inv("/" + id));
            Map<?, ?> mirrorAfter = get(ANADOLU_ADMIN, inv("/" + mirrorId));
            assertThat(dec(saleAfter, "returned")).isEqualByComparingTo(dec(ret, "gross"));
            assertThat(dec(mirrorAfter, "returned")).isEqualByComparingTo(dec(ret, "gross"));
            assertThat(new BigDecimal(lines(mirrorAfter).getFirst().get("returnedQuantity").toString())).isEqualByComparingTo("1");
            assertThat(returns(saleAfter)).hasSize(1);
            // Aynı satır bir daha iade edilemez (miktarı 1'di).
            as(KADIKOY_OWNER).post().uri(inv("/" + id + "/returns")).body(Map.of("version", version(saleAfter),
                            "lines", List.of(Map.of("lineId", firstLine.get("id"), "quantity", 1)))).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("invoice.return-exceeds");

            // Distribütörün defterinde bayi carisi: alış (alacak), ödeme (borç), alış iadesi (borç).
            Map<?, ?> dealerAccount = get(ANADOLU_ADMIN, "/api/v1/accounting/accounts/" + mirror.get("accountId"));
            assertThat(dealerAccount.get("kind")).isEqualTo("DEALER");
            assertThat(statement(dealerAccount)).extracting(l -> String.valueOf(l.get("refNumber")))
                    .contains(mirror.get("number").toString(), mirrorReturn.get("number").toString());
        }

        @Test
        void receivedTransferBecomesSalesDraftForSender() {
            UUID central = warehouse(ORG_ANADOLU, "MERKEZ");
            UUID dealer = warehouse(ORG_KADIKOY, "ANA");
            Map<?, ?> row = content(get(ANADOLU_ADMIN, "/api/v1/inventory/warehouses/" + central + "/stock?onlyInStock=true&size=100"))
                    .stream().filter(r -> ((Number) r.get("available")).intValue() >= 2).findFirst().orElseThrow();
            UUID part = UUID.fromString(((Map<?, ?>) row.get("part")).get("id").toString());
            Map<?, ?> t = post(ANADOLU_ADMIN, "/api/v1/inventory/transfers", Map.of("fromWarehouseId", central, "toWarehouseId", dealer,
                    "lines", List.of(Map.of("partId", part, "quantity", 2, "unitPrice", "125.50"))), 201);
            post(KADIKOY_OWNER, "/api/v1/inventory/transfers/" + t.get("id") + "/receive", null, 200);

            Map<?, ?> draft = awaitInvoice(ANADOLU_ADMIN, t.get("id"));
            assertThat(draft.get("sourceType")).isEqualTo("TRANSFER");
            assertThat(draft.get("counterpartyName")).isEqualTo("Kadıköy Motor");
            assertThat(dec(draft, "net")).isEqualByComparingTo("251.00");

            Map<?, ?> sale = post(ANADOLU_ADMIN, inv("/" + draft.get("id") + "/issue"), Map.of("version", version(draft)), 200);
            Map<?, ?> purchase = get(KADIKOY_OWNER, inv("/" + sale.get("counterpartInvoiceId")));
            assertThat(purchase.get("type")).isEqualTo("PURCHASE");
            assertThat(purchase.get("sourceNumber")).isEqualTo(t.get("number"));
        }
    }

    @Nested
    class ManualAndScope {

        @Test
        void manualPurchaseFromSupplierWithAdvancePayment() {
            Map<?, ?> supplier = post(KADIKOY_OWNER, "/api/v1/accounting/accounts", Map.of("kind", "SUPPLIER",
                    "name", "Yağcı Ticaret " + SERIAL.incrementAndGet(), "taxNumber", "1234567890"), 201);
            String accountId = supplier.get("id").toString();

            Map<?, ?> draft = post(KADIKOY_OWNER, inv(""), Map.of("type", "PURCHASE", "accountId", accountId, "paymentTermDays", 15,
                    "lines", List.of(line("Motor yağı 10W40", 12, "180.00", 20), line("Nakliye", 1, "250.00", 20))), 201);
            assertThat(dec(draft, "net")).isEqualByComparingTo("2410.00");
            assertThat(dec(draft, "gross")).isEqualByComparingTo("2892.00");

            draft = put(KADIKOY_OWNER, inv("/" + draft.get("id")), Map.of("version", version(draft), "accountId", accountId,
                    "paymentTermDays", 30, "lines", List.of(line("Motor yağı 10W40", 10, "180.00", 20))));
            assertThat(dec(draft, "gross")).isEqualByComparingTo("2160.00");

            Map<?, ?> purchase = post(KADIKOY_OWNER, inv("/" + draft.get("id") + "/issue"), Map.of("version", version(draft)), 200);
            assertThat(purchase.get("number").toString()).startsWith("AF-");
            assertThat(purchase.get("dueDate")).isEqualTo(LocalDate.now().plusDays(30).toString());

            // 2.500 ödenir, 2.160'ı faturaya dağıtılır; kalan 340 tedarikçide avans olarak kalır (bakiye borç tarafında).
            Map<?, ?> p = post(KADIKOY_OWNER, "/api/v1/accounting/payments",
                    payment("DISBURSEMENT", accountId, new BigDecimal("2500"), purchase.get("id").toString(), new BigDecimal("2160")), 201);
            assertThat(dec(p, "unallocated")).isEqualByComparingTo("340");
            Map<?, ?> account = get(KADIKOY_OWNER, "/api/v1/accounting/accounts/" + accountId);
            assertThat(dec(account, "balance")).isEqualByComparingTo("340");
            List<Map<?, ?>> open = list(KADIKOY_OWNER, "/api/v1/accounting/payments/open-invoices?accountId=" + accountId + "&direction=DISBURSEMENT");
            assertThat(open).isEmpty();
        }

        @Test
        void unregisteredDealerAndDistributorAreOpenedByNameAndNotMirrored() {
            for (String kind : List.of("DEALER", "DISTRIBUTOR")) {
                Map<?, ?> account = post(ANADOLU_ADMIN, "/api/v1/accounting/accounts", Map.of("kind", kind,
                        "name", "Platform Dışı " + SERIAL.incrementAndGet()), 201);
                assertThat(account.get("kind")).isEqualTo(kind);
                assertThat(account.get("linked")).isEqualTo(false);
                Map<?, ?> draft = post(ANADOLU_ADMIN, inv(""), Map.of("type", "SALES", "accountId", account.get("id"),
                        "paymentTermDays", 0, "lines", List.of(line("Kask", 1, "1000", 20))), 201);
                Map<?, ?> sale = post(ANADOLU_ADMIN, inv("/" + draft.get("id") + "/issue"), Map.of("version", version(draft)), 200);
                assertThat(sale.get("counterpartInvoiceId")).isNull();
            }
            // Vergi numarası ağdaki kayıtlı bayiye aitse ikinci, bağsız cari açılamaz.
            String tax = jdbc.sql("select tax_number from organization where id = :id").param("id", ORG_KADIKOY).query(String.class).single();
            as(ANADOLU_ADMIN).post().uri("/api/v1/accounting/accounts").body(Map.of("kind", "DEALER", "name", "X", "taxNumber", tax))
                    .exchange().expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("account.organization-registered");
        }

        @Test
        void registeredOrganizationIsOpenedFromTheNetworkOnce() {
            // Kadıköy ile Çankaya'nın ortak distribütörü Anadolu: seed'de carileri yok. Platform ve teknisyen listeyi göremez.
            String path = "/api/v1/accounting/accounts/organizations";
            assertThat(list(KADIKOY_OWNER, path)).filteredOn(p -> p.get("organizationId").equals(ORG_CANKAYA.toString()))
                    .singleElement().satisfies(p -> {
                        assertThat(p.get("kind")).isEqualTo("DEALER");
                        assertThat(p.get("accountCode")).isNull();
                    });
            assertThat(list(KADIKOY_OWNER, path)).noneMatch(p -> p.get("organizationId").equals(ORG_KADIKOY.toString()));
            as(PLATFORM_ADMIN).get().uri(path).exchange().expectStatus().isForbidden();
            as(KADIKOY_TECHNICIAN).get().uri(path).exchange().expectStatus().isForbidden();

            Map<?, ?> account = post(KADIKOY_OWNER, path + "/" + ORG_CANKAYA, null, 201);
            assertThat(account.get("linked")).isEqualTo(true);
            assertThat(account.get("name")).isEqualTo("Çankaya Motor");
            as(KADIKOY_OWNER).post().uri(path + "/" + ORG_CANKAYA).exchange()
                    .expectStatus().isEqualTo(422).expectBody().jsonPath("$.code").isEqualTo("account.already-open");
            assertThat(list(KADIKOY_OWNER, path)).filteredOn(p -> p.get("organizationId").equals(ORG_CANKAYA.toString()))
                    .singleElement().satisfies(p -> assertThat(p.get("accountCode")).isEqualTo(account.get("code")));

            // Çankaya'nın Ege ile bağı yok: ağ dışındaki organizasyon varlığı belli edilmeden reddedilir.
            as(EGE_ADMIN).post().uri(path + "/" + ORG_CANKAYA).exchange().expectStatus().isNotFound();
        }

        @Test
        void manualDraftCanBeDeletedAndBooksAreSeparate() {
            Map<?, ?> supplier = post(KADIKOY_OWNER, "/api/v1/accounting/accounts", Map.of("kind", "CUSTOMER",
                    "name", "Peşin Müşteri " + SERIAL.incrementAndGet()), 201);
            Map<?, ?> draft = post(KADIKOY_OWNER, inv(""), Map.of("type", "SALES", "accountId", supplier.get("id"), "paymentTermDays", 0,
                    "lines", List.of(line("Kask", 1, "2000", 20))), 201);
            String id = draft.get("id").toString();

            // Başka bayi ve distribütör bu faturayı ve cariyi göremez; platform görür ama işlem yapamaz.
            as(BORNOVA_OWNER).get().uri(inv("/" + id)).exchange().expectStatus().isForbidden();
            as(ANADOLU_ADMIN).get().uri("/api/v1/accounting/accounts/" + supplier.get("id")).exchange().expectStatus().isForbidden();
            assertThat(get(PLATFORM_ADMIN, inv("/" + id)).get("ownerName")).isEqualTo("Kadıköy Motor");
            as(PLATFORM_ADMIN).post().uri(inv("/" + id + "/issue")).body(Map.of("version", version(draft))).exchange()
                    .expectStatus().isForbidden();
            as(PLATFORM_ADMIN).post().uri("/api/v1/accounting/accounts").body(Map.of("kind", "CUSTOMER", "name", "X")).exchange()
                    .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("accounting.platform-readonly");
            // Bornova Kadıköy'ün carisiyle fatura açamaz.
            as(BORNOVA_OWNER).post().uri(inv("")).body(Map.of("type", "SALES", "accountId", supplier.get("id"), "paymentTermDays", 0,
                    "lines", List.of(line("Kask", 1, "2000", 20)))).exchange().expectStatus().isForbidden();
            // Teknisyenin muhasebe yetkisi yok.
            as(KADIKOY_TECHNICIAN).get().uri(inv("")).exchange().expectStatus().isForbidden();

            as(KADIKOY_OWNER).delete().uri(inv("/" + id + "?version=" + version(draft))).exchange().expectStatus().isNoContent();
            as(KADIKOY_OWNER).get().uri(inv("/" + id)).exchange().expectStatus().isNotFound();
        }

        @Test
        void listsFilterByStatusAndText() {
            Map<?, ?> customer = post(KADIKOY_OWNER, "/api/v1/accounting/accounts", Map.of("kind", "CUSTOMER",
                    "name", "Filtre Müşteri " + SERIAL.incrementAndGet()), 201);
            Map<?, ?> draft = post(KADIKOY_OWNER, inv(""), Map.of("type", "SALES", "accountId", customer.get("id"), "paymentTermDays", 0,
                    "lines", List.of(line("Eldiven", 2, "350", 20))), 201);
            String name = customer.get("name").toString();
            assertThat(content(get(KADIKOY_OWNER, inv("?status=DRAFT&q=" + name)))).hasSize(1);
            assertThat(content(get(KADIKOY_OWNER, inv("?status=ISSUED&q=" + name)))).isEmpty();
            assertThat(content(get(BORNOVA_OWNER, inv("?q=" + name)))).isEmpty();
            post(KADIKOY_OWNER, inv("/" + draft.get("id") + "/issue"), Map.of("version", version(draft)), 200);
            assertThat(content(get(KADIKOY_OWNER, inv("?paymentStatus=UNPAID&q=" + name)))).hasSize(1);
            assertThat(content(get(KADIKOY_OWNER, "/api/v1/accounting/accounts?q=" + name)).getFirst().get("balance"))
                    .isEqualTo(840.0);
        }
    }

    // --- yardımcılar: iş emri ve garanti ---

    private Object firstCustomer() {
        return content(get(KADIKOY_OWNER, "/api/v1/service/customers?size=1")).getFirst().get("id");
    }

    /** Kadıköy'de yeni bir K125N için iş emri: her ödeyen için bir işçilik satırı, sonra tamamla. */
    private Map<?, ?> completedWorkOrder(Object customerId, String... payers) {
        Map<?, ?> vehicle = post(KADIKOY_OWNER, "/api/v1/service/vehicles", Map.of("vin", "NKAK125N0TB%06d".formatted(SERIAL.incrementAndGet()),
                "modelId", model(), "warrantyStart", LocalDate.now().minusMonths(3).toString(), "km", 1_000,
                "plate", "34MHS" + (100 + SERIAL.get() % 900)), 201);
        Map<?, ?> wo = post(KADIKOY_OWNER, "/api/v1/service/work-orders", Map.of("vehicleId", vehicle.get("id"),
                "customerId", customerId, "warehouseId", warehouse(ORG_KADIKOY, "ANA"), "km", 1_000, "complaint", "Fren sesi"), 201);
        String id = wo.get("id").toString();
        for (String payer : payers) {
            wo = post(KADIKOY_OWNER, "/api/v1/service/work-orders/" + id + "/labor-lines",
                    Map.of("version", version(wo), "operationId", laborOperation(), "payer", payer), 200);
        }
        wo = act(id, "request-approval", wo, "Balata bitmiş");
        wo = act(id, "customer-approval", wo, "Müşteri, yüz yüze");
        return act(id, "complete", wo, null);
    }

    /** İki garanti satırlı iş emrinden başvuru: biri tam onay, diğeri kısmi onay. */
    private Map<?, ?> decidedClaim() {
        Map<?, ?> wo = completedWorkOrder(firstCustomer(), "WARRANTY", "WARRANTY");
        await().atMost(15, TimeUnit.SECONDS).until(() -> !content(get(KADIKOY_OWNER, "/api/v1/warranty/claims?workOrderId=" + wo.get("id"))).isEmpty());
        String id = content(get(KADIKOY_OWNER, "/api/v1/warranty/claims?workOrderId=" + wo.get("id"))).getFirst().get("id").toString();
        Map<?, ?> claim = get(KADIKOY_OWNER, "/api/v1/warranty/claims/" + id);
        claim = post(KADIKOY_OWNER, "/api/v1/warranty/claims/" + id + "/submit", Map.of("version", version(claim)), 200);
        List<Map<?, ?>> claimLines = lines(claim);
        double second = ((Number) claimLines.get(1).get("claimedNet")).doubleValue();
        Map<String, Object> partial = new HashMap<>(Map.of("lineId", claimLines.get(1).get("id"), "decision", "PARTIAL",
                "approvedAmount", Math.floor(second * 50) / 100, "note", "Standart süre"));
        return post(ANADOLU_ADMIN, "/api/v1/warranty/claims/" + id + "/decision", Map.of("version", version(claim), "lines", List.of(
                Map.of("lineId", claimLines.get(0).get("id"), "decision", "APPROVED"), partial)), 200);
    }

    private Map<?, ?> awaitInvoice(UUID user, Object sourceId) {
        await().atMost(15, TimeUnit.SECONDS).until(() -> !invoicesOf(user, sourceId).isEmpty());
        return get(user, inv("/" + invoicesOf(user, sourceId).getFirst().get("id")));
    }

    private List<Map<?, ?>> invoicesOf(UUID user, Object sourceId) {
        return content(get(user, inv("?sourceId=" + sourceId)));
    }

    private boolean processed(String consumer, UUID eventId) {
        return jdbc.sql("select count(*) from processed_event where consumer = :c and event_id = :id")
                .param("c", consumer).param("id", eventId).query(Long.class).single() > 0;
    }

    private void send(String topic, String key, UUID eventId, String payload) {
        var record = new ProducerRecord<>(topic, key, payload);
        record.headers().add("event-id", eventId.toString().getBytes(StandardCharsets.UTF_8));
        kafka.send(record).join();
    }

    private UUID model() {
        return list(KADIKOY_OWNER, "/api/v1/service/vehicle-models").stream().filter(m -> "K125N".equals(m.get("code")))
                .map(m -> UUID.fromString(m.get("id").toString())).findFirst().orElseThrow();
    }

    private UUID laborOperation() {
        return list(KADIKOY_OWNER, "/api/v1/catalog/labor-operations?distributorId=" + ORG_ANADOLU + "&modelId=" + model()).stream()
                .filter(o -> Boolean.TRUE.equals(o.get("active"))).map(o -> UUID.fromString(o.get("id").toString())).findFirst().orElseThrow();
    }

    private UUID warehouse(UUID organizationId, String code) {
        return list(PLATFORM_ADMIN, "/api/v1/inventory/warehouses?organizationId=" + organizationId).stream()
                .filter(w -> code.equals(w.get("code"))).map(w -> UUID.fromString(w.get("id").toString())).findFirst().orElseThrow();
    }

    private Map<?, ?> act(String id, String action, Map<?, ?> wo, String text) {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version(wo));
        if (text != null) body.put("text", text);
        return post(KADIKOY_OWNER, "/api/v1/service/work-orders/" + id + "/actions/" + action, body, 200);
    }

    // --- yardımcılar: gövdeler ---

    private static Map<String, Object> line(String description, int qty, String price, int vat) {
        return Map.of("description", description, "quantity", qty, "unitPrice", price, "vatRate", vat);
    }

    private static Map<String, Object> payment(String direction, String accountId, BigDecimal amount, String invoiceId, BigDecimal share) {
        return Map.of("direction", direction, "accountId", accountId, "date", LocalDate.now().toString(), "amount", amount,
                "method", "BANK_TRANSFER", "allocations", List.of(Map.of("invoiceId", invoiceId, "amount", share)));
    }

    private static String inv(String suffix) {
        return "/api/v1/accounting/invoices" + suffix;
    }

    // --- yardımcılar: HTTP ---

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        var spec = as(user).post().uri(uri);
        return (body == null ? spec : spec.body(body)).exchange().expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private Map<?, ?> put(UUID user, String uri, Object body) {
        return as(user).put().uri(uri).body(body).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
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
    private static List<Map<?, ?>> lines(Map<?, ?> m) {
        return (List<Map<?, ?>>) m.get("lines");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> statement(Map<?, ?> m) {
        return (List<Map<?, ?>>) m.get("statement");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> payments(Map<?, ?> m) {
        return (List<Map<?, ?>>) m.get("payments");
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> returns(Map<?, ?> m) {
        return (List<Map<?, ?>>) m.get("returns");
    }

    private static BigDecimal dec(Map<?, ?> m, String key) {
        return new BigDecimal(m.get(key).toString());
    }

    private static long version(Map<?, ?> m) {
        return ((Number) m.get("version")).longValue();
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
