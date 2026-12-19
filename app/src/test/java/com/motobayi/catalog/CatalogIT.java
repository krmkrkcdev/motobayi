package com.motobayi.catalog;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Katalog modülü uçtan uca: kiracı kapsamı, Türkçe arama, model uyumluluğu, işçilik fiyatı, garanti kontrolü.
 * Sentetik katalog (V9200) yalnızca okunur; yazan testler benzersiz kodlarla kendi kayıtlarını açar.
 */
@IntegrationTest
class CatalogIT {

    static final int TOTAL_SEED_PARTS = 520;

    @Autowired
    RestTestClient http;

    @Nested
    class TenantScope {

        @Test
        void dealerSeesOnlyCatalogsOfItsDistributors() {
            Map<?, ?> kadikoy = get(KADIKOY_OWNER, "/api/v1/catalog/parts?size=1");
            Map<?, ?> bornova = get(BORNOVA_OWNER, "/api/v1/catalog/parts?size=100");

            assertThat(((Number) kadikoy.get("totalElements")).intValue()).isEqualTo(TOTAL_SEED_PARTS);
            assertThat(((Number) bornova.get("totalElements")).intValue()).isBetween(1, TOTAL_SEED_PARTS - 1);
            assertThat(content(bornova)).allSatisfy(p -> assertThat(p.get("distributorId")).isEqualTo(ORG_EGE.toString()));
        }

        @Test
        void dealerCannotRequestCatalogOfUnrelatedDistributor() {
            as(BORNOVA_OWNER).get().uri("/api/v1/catalog/parts?distributorId=" + ORG_ANADOLU).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("catalog.not-visible");
        }

        @Test
        void distributorSelectorListsOnlyVisibleDistributors() {
            as(BORNOVA_OWNER).get().uri("/api/v1/catalog/distributors").exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$[*].name").isEqualTo(List.of("Ege Motor Distribütörlük Ltd."));
            as(PLATFORM_ADMIN).get().uri("/api/v1/catalog/distributors").exchange()
                    .expectBody().jsonPath("$.length()").isEqualTo(2);
        }

        @Test
        void dealerCannotEditCatalog() {
            as(KADIKOY_OWNER).post().uri("/api/v1/catalog/part-groups")
                    .body(Map.of("code", "TEST", "name", "Test")).exchange()
                    .expectStatus().isForbidden();
        }

        @Test
        void technicianCanSearchPartsButNotSeeLaborPrices() {
            as(KADIKOY_TECHNICIAN).get().uri("/api/v1/catalog/brands").exchange().expectStatus().isOk();
            as(KADIKOY_TECHNICIAN).get().uri("/api/v1/catalog/labor-rates?distributorId=" + ORG_ANADOLU).exchange()
                    .expectStatus().isForbidden();
        }
    }

    @Nested
    class PartSearch {

        @Test
        void searchIsCaseInsensitiveWithTurkishLetters() {
            List<Map<?, ?>> parts = content(get(ANADOLU_ADMIN, "/api/v1/catalog/parts?size=100&q=YAĞ FİLTRESİ"));

            assertThat(parts).isNotEmpty();
            assertThat(parts).allSatisfy(p -> assertThat((String) p.get("name")).containsIgnoringCase("yağ filtresi"));
        }

        @Test
        void modelFilterReturnsFittingAndUniversalPartsOnly() {
            UUID k125 = modelId(ANADOLU_ADMIN, "K125N");
            List<Map<?, ?>> parts = content(get(ANADOLU_ADMIN, "/api/v1/catalog/parts?size=100&q=yağ&modelId=" + k125));

            assertThat(parts).extracting(p -> (String) p.get("name"))
                    .contains("Motor yağı 10W-40 1L", "Yağ filtresi - Kartal K125 Naked")
                    .noneMatch(name -> name.contains("K250"));
            assertThat(parts).allSatisfy(p -> assertThat(
                    (boolean) p.get("universal") || fitModelIds(p).contains(k125.toString())).isTrue());
        }

        @Test
        void wildcardCharactersAreSearchedLiterally() {
            assertThat(content(get(ANADOLU_ADMIN, "/api/v1/catalog/parts?q=%25"))).isEmpty();
        }

        @Test
        void pageSizeIsCapped() {
            Map<?, ?> page = get(KADIKOY_OWNER, "/api/v1/catalog/parts?size=100000");
            assertThat(page.get("size")).isEqualTo(100);
            assertThat(content(page)).hasSize(100);
        }
    }

    @Nested
    class PartMaintenance {

        @Test
        void distributorCreatesAndUpdatesPartWithOptimisticLocking() {
            String code = "TEST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
            UUID group = groupId(ANADOLU_ADMIN, "FREN");
            UUID model = modelId(ANADOLU_ADMIN, "K250N");

            Map<?, ?> created = as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/parts")
                    .body(partRequest(code, group, List.of(model), null)).exchange()
                    .expectStatus().isCreated()
                    .returnResult(Map.class).getResponseBody();
            assertThat(created.get("priceWithVat")).isEqualTo(120.0);
            String id = (String) created.get("id");

            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/parts/" + id)
                    .body(partRequest(code, group, List.of(model), 0)).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.version").isEqualTo(1);

            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/parts/" + id)
                    .body(partRequest(code, group, List.of(model), 0)).exchange()
                    .expectStatus().isEqualTo(409)
                    .expectBody().jsonPath("$.code").isEqualTo("concurrency.conflict");
        }

        @Test
        void partCannotBeLinkedToAnotherDistributorsModel() {
            UUID egeModel = modelId(EGE_ADMIN, "R125S");

            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/parts")
                    .body(partRequest("TEST-CROSS", groupId(ANADOLU_ADMIN, "FREN"), List.of(egeModel), null)).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("catalog.invalid-model");
        }

        @Test
        void duplicateCodeIsRejected() {
            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/parts")
                    .body(partRequest("an-sarf-001", groupId(ANADOLU_ADMIN, "BAKIM"), List.of(), null, true)).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("part.code-taken");
        }

        @Test
        void newPartGroupCanBeUsedByPartsOfItsDistributorOnly() {
            Map<?, ?> group = as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/part-groups")
                    .body(Map.of("code", "test-grup", "name", "Test grubu")).exchange()
                    .expectStatus().isCreated()
                    .returnResult(Map.class).getResponseBody();
            assertThat(group.get("code")).isEqualTo("TEST-GRUP");
            assertThat(group.get("distributorId")).isEqualTo(ORG_ANADOLU.toString());
            UUID id = groupId(ANADOLU_ADMIN, "TEST-GRUP");

            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/parts")
                    .body(partRequest("TEST-GRUP-001", id, List.of(), null, true)).exchange()
                    .expectStatus().isCreated()
                    .expectBody().jsonPath("$.partGroupName").isEqualTo("Test grubu");
            as(EGE_ADMIN).post().uri("/api/v1/catalog/parts")
                    .body(partRequest("TEST-GRUP-002", id, List.of(), null, true)).exchange()
                    .expectStatus().isEqualTo(422);
        }

        @Test
        void duplicatePartGroupCodeIsRejected() {
            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/part-groups")
                    .body(Map.of("code", "fren", "name", "Fren 2")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("part-group.code-taken");
        }
    }

    @Nested
    class Labor {

        // FREN-ON varsayılan 0,6 saat; K400A (400 cc adventure) için seed'de 0,93 saat.
        @Test
        void quoteUsesModelHoursAndDealerSpecificRate() {
            String uri = laborQuoteUri("2026-06-01") + "&dealerId=" + ORG_CANKAYA;

            as(KADIKOY_OWNER).get().uri(uri).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.hours").isEqualTo(0.93)
                    .jsonPath("$.hourlyRate").isEqualTo(950.0)
                    .jsonPath("$.dealerSpecificRate").isEqualTo(true)
                    .jsonPath("$.netAmount").isEqualTo(883.5);

            as(ANADOLU_ADMIN).get().uri(uri).exchange()
                    .expectBody().jsonPath("$.netAmount").isEqualTo(790.5);
        }

        @Test
        void quoteUsesRateInEffectOnTheDate() {
            as(ANADOLU_ADMIN).get().uri(laborQuoteUri("2027-02-01")).exchange()
                    .expectBody()
                    .jsonPath("$.hourlyRate").isEqualTo(990.0)
                    .jsonPath("$.netAmount").isEqualTo(920.7);
        }

        @Test
        void dealerDoesNotSeeOtherDealersNegotiatedRates() {
            as(KADIKOY_OWNER).get().uri("/api/v1/catalog/labor-rates?distributorId=" + ORG_EGE).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.length()").isEqualTo(1)
                    .jsonPath("$[0].validFrom").isEqualTo("2026-01-01");
            as(EGE_ADMIN).get().uri("/api/v1/catalog/labor-rates").exchange()
                    .expectBody().jsonPath("$.length()").isEqualTo(2);
        }

        @Test
        void rateCannotStartInThePastOrTargetUnlinkedDealer() {
            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/labor-rates")
                    .body(Map.of("hourlyRate", 1000, "validFrom", "2020-01-01")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("labor-rate.past-date");
            as(ANADOLU_ADMIN).post().uri("/api/v1/catalog/labor-rates")
                    .body(Map.of("dealerId", ORG_BORNOVA, "hourlyRate", 1000, "validFrom", "2099-01-01")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("labor-rate.dealer-not-linked");
        }

        private String laborQuoteUri(String date) {
            UUID op = ((List<Map<?, ?>>) as(ANADOLU_ADMIN).get().uri("/api/v1/catalog/labor-operations").exchange()
                    .returnResult(new ParameterizedTypeReference<List<Map<?, ?>>>() {
                    }).getResponseBody())
                    .stream().filter(o -> "FREN-ON".equals(o.get("code")))
                    .map(o -> UUID.fromString((String) o.get("id"))).findFirst().orElseThrow();
            return "/api/v1/catalog/labor-quote?operationId=" + op + "&modelId=" + modelId(ANADOLU_ADMIN, "K400A") + "&date=" + date;
        }
    }

    @Nested
    class Warranty {

        @Test
        void partGroupRuleOverridesModelRule() {
            String base = "/api/v1/catalog/warranty-check?modelId=" + modelId(KADIKOY_OWNER, "K125N")
                    + "&saleDate=2025-03-15&serviceDate=2025-10-01";

            as(KADIKOY_OWNER).get().uri(base + "&km=100").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.covered").isEqualTo(true)
                    .jsonPath("$.expiresOn").isEqualTo("2027-03-15");
            as(KADIKOY_OWNER).get().uri(base + "&km=100&partGroupId=" + groupId(KADIKOY_OWNER, "AKU", ORG_ANADOLU)).exchange()
                    .expectBody()
                    .jsonPath("$.covered").isEqualTo(false)
                    .jsonPath("$.reason").isEqualTo("TIME_EXPIRED")
                    .jsonPath("$.partGroupSpecific").isEqualTo(true);
            as(KADIKOY_OWNER).get().uri(base + "&km=25000").exchange()
                    .expectBody().jsonPath("$.reason").isEqualTo("KM_EXCEEDED");
        }

        @Test
        void modelWideRuleCannotBeDeleted() {
            List<Map<?, ?>> rules = as(ANADOLU_ADMIN).get()
                    .uri("/api/v1/catalog/warranty-rules?modelId=" + modelId(ANADOLU_ADMIN, "V125S")).exchange()
                    .returnResult(new ParameterizedTypeReference<List<Map<?, ?>>>() {
                    }).getResponseBody();
            assertThat(rules).hasSize(3);
            assertThat(rules.getFirst().get("partGroupId")).isNull();

            as(ANADOLU_ADMIN).delete().uri("/api/v1/catalog/warranty-rules/" + rules.getFirst().get("id")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("warranty-rule.base-required");
        }

        @Test
        void policyIsPerDistributorAndUpdatesWithVersionCheck() {
            // EGE seed'de kendi politikasıyla (V9201); bayi kendi distribütörününkini görür.
            as(BORNOVA_OWNER).get().uri("/api/v1/catalog/policy").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.distributorId").isEqualTo(ORG_EGE.toString())
                    .jsonPath("$.preApprovalRequired").isEqualTo(true)
                    .jsonPath("$.photoPolicy").isEqualTo("REQUIRED");
            as(KADIKOY_OWNER).get().uri("/api/v1/catalog/policy").exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("catalog.distributor-required");

            // Garanti başvuru süresi 1-365 gün.
            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/policy")
                    .body(Map.of("preApprovalRequired", true, "photoPolicy", "REQUIRED", "claimSubmissionDays", 0, "version", 0)).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("policy.invalid-claim-days");

            Map<String, Object> change = Map.of("preApprovalRequired", true, "photoPolicy", "REQUIRED", "claimSubmissionDays", 45, "version", 0);
            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/policy").body(change).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.version").isEqualTo(1)
                    .jsonPath("$.claimSubmissionDays").isEqualTo(45);
            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/policy").body(change).exchange()
                    .expectStatus().isEqualTo(409);

            // Testler aynı veritabanını paylaşır: ANADOLU'yu varsayılana döndür ki iş emri testleri etkilenmesin.
            as(ANADOLU_ADMIN).put().uri("/api/v1/catalog/policy")
                    .body(Map.of("preApprovalRequired", false, "photoPolicy", "OPTIONAL", "claimSubmissionDays", 30, "version", 1)).exchange()
                    .expectStatus().isOk();
        }
    }

    // --- yardımcılar ---

    private Map<String, Object> partRequest(String code, UUID group, List<UUID> models, Integer version) {
        return partRequest(code, group, models, version, false);
    }

    private Map<String, Object> partRequest(String code, UUID group, List<UUID> models, Integer version, boolean universal) {
        var body = new java.util.HashMap<String, Object>(Map.of("code", code, "name", "Test balatası", "partGroupId", group,
                "unit", "SET", "listPrice", 100, "vatRate", 20, "universal", universal, "fitModelIds", models, "active", true));
        if (version != null) {
            body.put("version", version);
        }
        return body;
    }

    private UUID modelId(UUID user, String code) {
        List<Map<?, ?>> brands = as(user).get().uri("/api/v1/catalog/brands").exchange()
                .returnResult(new ParameterizedTypeReference<List<Map<?, ?>>>() {
                }).getResponseBody();
        return brands.stream()
                .flatMap(b -> ((List<Map<?, ?>>) b.get("models")).stream())
                .filter(m -> code.equals(m.get("code")))
                .map(m -> UUID.fromString((String) m.get("id")))
                .findFirst().orElseThrow();
    }

    private UUID groupId(UUID user, String code) {
        return groupId(user, code, null);
    }

    private UUID groupId(UUID user, String code, UUID distributorId) {
        String uri = "/api/v1/catalog/part-groups" + (distributorId == null ? "" : "?distributorId=" + distributorId);
        return as(user).get().uri(uri).exchange()
                .returnResult(new ParameterizedTypeReference<List<Map<?, ?>>>() {
                }).getResponseBody().stream()
                .filter(g -> code.equals(g.get("code")))
                .map(g -> UUID.fromString((String) g.get("id")))
                .findFirst().orElseThrow();
    }

    private Map<?, ?> get(UUID user, String uri) {
        return as(user).get().uri(uri).exchange().expectStatus().isOk().returnResult(Map.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<?, ?>> content(Map<?, ?> page) {
        return (List<Map<?, ?>>) page.get("content");
    }

    @SuppressWarnings("unchecked")
    private static List<String> fitModelIds(Map<?, ?> part) {
        return ((List<Map<String, Object>>) part.get("fitModels")).stream().map(m -> (String) m.get("id")).toList();
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
