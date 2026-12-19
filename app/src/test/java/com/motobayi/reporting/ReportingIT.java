package com.motobayi.reporting;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Aşama 7: raporlar. Rakamları doğrudan SQL ile karşılaştırır (rapor "kendine göre doğru" değil, kaynakla tutarlı olmalı)
 * ve kiracı kapsamını sınar: bayi yalnızca kendini, distribütör yalnızca kendisiyle ilgili kayıtları görür.
 */
@IntegrationTest
class ReportingIT {

    static final AtomicInteger SERIAL = new AtomicInteger();

    /** Ay penceresinin başı (Türkiye saatiyle, bu ay dahil 36 ay). */
    static final String WINDOW = "date_trunc('month', now() at time zone 'Europe/Istanbul')::date - interval '35 months'";

    @Autowired
    RestTestClient http;

    @Autowired
    JdbcClient jdbc;

    @Test
    void openWorkOrdersAreScopedToDealerOrDistributor() {
        Map<?, ?> dealer = get(KADIKOY_OWNER, "/api/v1/reports/work-orders");
        long expected = count("select count(*) from work_order where dealer_id = :o and status not in ('COMPLETED','DELIVERED','CANCELLED')", ORG_KADIKOY);
        assertThat(number(dealer, "open").longValue()).isEqualTo(expected);
        assertThat(ids(list(dealer, "byDealer"), "organizationId")).isSubsetOf(Set.of(ORG_KADIKOY.toString()));

        Map<?, ?> distributor = get(ANADOLU_ADMIN, "/api/v1/reports/work-orders");
        long anadolu = count("select count(*) from work_order where distributor_id = :o and status not in ('COMPLETED','DELIVERED','CANCELLED')", ORG_ANADOLU);
        assertThat(number(distributor, "open").longValue()).isEqualTo(anadolu);
        for (Map<?, ?> w : list(distributor, "oldest")) {
            UUID dist = jdbc.sql("select distributor_id from work_order where id = :id").param("id", UUID.fromString(w.get("id").toString()))
                    .query(UUID.class).single();
            assertThat(dist).isEqualTo(ORG_ANADOLU);
        }
    }

    @Test
    void warrantyReportMatchesClaimsAndDistributorSeesOnlyItsOwn() {
        refresh();
        Map<?, ?> dealer = get(KADIKOY_OWNER, "/api/v1/reports/warranty?months=36");
        long decided = count("select count(*) from warranty_claim where dealer_id = :o and decided_at is not null and "
                + "(decided_at at time zone 'Europe/Istanbul')::date >= " + WINDOW, ORG_KADIKOY);
        assertThat(number(dealer, "decided").longValue()).isEqualTo(decided);
        BigDecimal approved = jdbc.sql("""
                select coalesce(sum(l.approved_net), 0) from warranty_claim c join warranty_claim_line l on l.claim_id = c.id
                where c.dealer_id = :o and c.decided_at is not null and (c.decided_at at time zone 'Europe/Istanbul')::date >= %s
                """.formatted(WINDOW)).param("o", ORG_KADIKOY).query(BigDecimal.class).single();
        assertThat(new BigDecimal(dealer.get("approvedNet").toString())).isEqualByComparingTo(approved);
        assertThat(new BigDecimal(dealer.get("approvalRate").toString())).isBetween(BigDecimal.ZERO, BigDecimal.ONE);

        Map<?, ?> distributor = get(EGE_ADMIN, "/api/v1/reports/warranty?months=36");
        Set<String> dealers = ids(list(distributor, "byDealer"), "dealerId");
        Set<String> linked = jdbc.sql("select distinct dealer_id::text from warranty_claim where distributor_id = :o")
                .param("o", ORG_EGE).query(String.class).set();
        assertThat(dealers).isSubsetOf(linked);
    }

    @Test
    void turnoverReadModelChangesOnlyAfterRefresh() {
        refresh();
        BigDecimal before = new BigDecimal(get(BORNOVA_OWNER, "/api/v1/reports/turnover?months=1").get("net").toString());

        issueSale(BORNOVA_OWNER, "1000");
        assertThat(new BigDecimal(get(BORNOVA_OWNER, "/api/v1/reports/turnover?months=1").get("net").toString()))
                .as("okuma modeli henüz yenilenmedi").isEqualByComparingTo(before);

        refresh();
        Map<?, ?> after = get(BORNOVA_OWNER, "/api/v1/reports/turnover?months=1");
        assertThat(new BigDecimal(after.get("net").toString())).isEqualByComparingTo(before.add(new BigDecimal("1000")));
        assertThat(after.get("byOrganization")).isEqualTo(false);
        assertThat(get(BORNOVA_OWNER, "/api/v1/reports/turnover").get("freshness")).isNotNull();

        // Platform defter sahiplerine göre görür; Bornova orada.
        Map<?, ?> platform = get(PLATFORM_ADMIN, "/api/v1/reports/turnover?months=1");
        assertThat(platform.get("byOrganization")).isEqualTo(true);
        assertThat(ids(list(platform, "top"), "id")).contains(ORG_BORNOVA.toString());
    }

    @Test
    void stockValueIsFifoLotsInScopeAndCriticalListIsOwn() {
        Map<?, ?> dealer = get(KADIKOY_OWNER, "/api/v1/reports/stock");
        BigDecimal value = jdbc.sql("""
                select coalesce(sum(l.remaining * l.unit_cost), 0) from stock_lot l join warehouse w on w.id = l.warehouse_id
                where w.organization_id = :o and l.remaining > 0
                """).param("o", ORG_KADIKOY).query(BigDecimal.class).single();
        assertThat(new BigDecimal(dealer.get("value").toString())).isEqualByComparingTo(value.setScale(2, java.math.RoundingMode.HALF_UP));
        assertThat(ids(list(dealer, "critical"), "dealerId")).isSubsetOf(Set.of(ORG_KADIKOY.toString()));

        // Distribütör: kendi deposu + bağlı bayilerin depoları; bağlı olmayan bayinin deposu asla.
        Map<?, ?> distributor = get(ANADOLU_ADMIN, "/api/v1/reports/stock");
        Set<String> allowed = jdbc.sql("""
                select w.id::text from warehouse w where w.organization_id = :o
                   or w.organization_id in (select dealer_id from dealer_distributor where distributor_id = :o)
                """).param("o", ORG_ANADOLU).query(String.class).set();
        assertThat(ids(list(distributor, "byWarehouse"), "warehouseId")).isNotEmpty().isSubsetOf(allowed);
    }

    @Test
    void accessRules() {
        as(KADIKOY_TECHNICIAN).get().uri("/api/v1/reports/stock").exchange().expectStatus().isForbidden();
        get(KADIKOY_WAREHOUSE, "/api/v1/reports/stock");
        as(KADIKOY_OWNER).post().uri("/api/v1/reports/refresh").exchange()
                .expectStatus().isForbidden().expectBody().jsonPath("$.code").isEqualTo("report.platform-only");
        Map<?, ?> refreshed = as(PLATFORM_ADMIN).post().uri("/api/v1/reports/refresh").exchange()
                .expectStatus().isOk().returnResult(Map.class).getResponseBody();
        assertThat(refreshed.get("refreshed")).isEqualTo(true);
    }

    // --- yardımcılar ---

    private void refresh() {
        as(PLATFORM_ADMIN).post().uri("/api/v1/reports/refresh").exchange().expectStatus().isOk();
    }

    private void issueSale(UUID user, String net) {
        Map<?, ?> account = post(user, "/api/v1/accounting/accounts", Map.of("kind", "CUSTOMER", "name", "Rapor Müşteri " + SERIAL.incrementAndGet()), 201);
        Map<?, ?> draft = post(user, "/api/v1/accounting/invoices", Map.of("type", "SALES", "accountId", account.get("id"), "paymentTermDays", 0,
                "lines", List.of(Map.of("description", "Bakım", "quantity", 1, "unitPrice", net, "vatRate", 20))), 201);
        post(user, "/api/v1/accounting/invoices/" + draft.get("id") + "/issue", Map.of("version", draft.get("version")), 200);
    }

    private long count(String sql, UUID org) {
        return jdbc.sql(sql).param("o", org).query(Long.class).single();
    }

    private static Number number(Map<?, ?> m, String key) {
        return (Number) m.get(key);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> list(Map<?, ?> m, String key) {
        return (List<Map<?, ?>>) m.get(key);
    }

    private static Set<String> ids(List<Map<?, ?>> rows, String key) {
        return rows.stream().map(r -> r.get(key).toString()).collect(Collectors.toSet());
    }

    private Map<?, ?> post(UUID user, String uri, Object body, int status) {
        return as(user).post().uri(uri).body(body).exchange().expectStatus().isEqualTo(status).returnResult(Map.class).getResponseBody();
    }

    private Map<?, ?> get(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
