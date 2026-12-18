package com.motobayi.identity;

import com.motobayi.support.IntegrationTest;
import com.motobayi.support.TestSecurityConfig;
import com.motobayi.support.TestSecurityConfig.FakeIdentityProvider;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.motobayi.support.SeedUsers.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * identity modülünün uçtan uca davranışı: gerçek HTTP + gerçek PostgreSQL + gerçek Redis.
 * Her test kendi verisini oluşturur ya da seed'i yalnızca okur; testler birbirini etkilemez.
 */
@IntegrationTest
class IdentityIT {

    @Autowired
    RestTestClient http;

    @Autowired
    FakeIdentityProvider identityProvider;

    @Nested
    class Authentication {

        @Test
        void requestWithoutTokenIsRejectedWithProblemJson() {
            http.get().uri("/api/v1/me").exchange()
                    .expectStatus().isUnauthorized()
                    .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                    .expectBody().jsonPath("$.code").isEqualTo("auth.unauthenticated");
        }

        @Test
        void validTokenOfUnknownUserIsRejected() {
            as(UUID.randomUUID()).get().uri("/api/v1/me").exchange()
                    .expectStatus().isUnauthorized();
        }

        @Test
        void tamperedTokenIsRejected() {
            String token = TestSecurityConfig.tokenFor(KADIKOY_TECHNICIAN);
            String tampered = token.substring(0, token.length() - 4) + "AAAA";
            http.get().uri("/api/v1/me").header("Authorization", "Bearer " + tampered).exchange()
                    .expectStatus().isUnauthorized();
        }
    }

    @Nested
    class Me {

        @Test
        void technicianSeesOnlyAssignedPagesInMenu() {
            as(KADIKOY_TECHNICIAN).get().uri("/api/v1/me").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.organization.name").isEqualTo("Kadıköy Motor")
                    .jsonPath("$.organization.type").isEqualTo("DEALER")
                    .jsonPath("$.permissions.SERVICE_WORK_ORDERS").isEqualTo("EDIT")
                    .jsonPath("$.menu[*].code").value(codes ->
                            assertThat((List<String>) codes).containsExactly("DASHBOARD", "SERVICE_WORK_ORDERS", "CATALOG_PARTS"));
        }
    }

    @Nested
    class PageAuthorization {

        @Test
        void technicianCannotOpenRoleAdministration() {
            as(KADIKOY_TECHNICIAN).get().uri("/api/v1/admin/roles").exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("auth.forbidden");
        }

        @Test
        void dealerOwnerCannotOpenRoleAdministrationEither() {
            as(KADIKOY_OWNER).get().uri("/api/v1/admin/roles").exchange().expectStatus().isForbidden();
        }

        @Test
        void platformAdminListsRolesWithPermissions() {
            as(PLATFORM_ADMIN).get().uri("/api/v1/admin/roles?organizationType=DEALER").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$[?(@.code == 'TECHNICIAN')].permissions.SERVICE_WORK_ORDERS").isEqualTo(List.of("EDIT"));
        }
    }

    @Nested
    class TenantIsolation {

        @Test
        void dealerOwnerSeesOnlyOwnOrganizationUsers() {
            as(KADIKOY_OWNER).get().uri("/api/v1/admin/users?size=100").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.content[*].organizationId").value(ids ->
                            assertThat((List<String>) ids).isNotEmpty().allMatch(ORG_KADIKOY.toString()::equals));
        }

        @Test
        void dealerOwnerCannotListAnotherDealersUsers() {
            as(KADIKOY_OWNER).get().uri("/api/v1/admin/users?organizationId=" + ORG_BORNOVA).exchange()
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("access.other-organization");
        }

        @Test
        void dealerOwnerCannotGrantPlatformRole() {
            as(KADIKOY_OWNER).put().uri("/api/v1/admin/users/{id}/roles", KADIKOY_TECHNICIAN)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("roleIds", List.of(ROLE_PLATFORM_ADMIN)))
                    .exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("user.role-org-type-mismatch");
        }

        @Test
        void distributorSeesItselfAndOnlyLinkedDealers() {
            as(ANADOLU_ADMIN).get().uri("/api/v1/admin/organizations").exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$[*].code").value(codes -> assertThat((List<String>) codes)
                            .contains("ANADOLU-MOTO", "KADIKOY-MOTOR", "CANKAYA-MOTOR")
                            .doesNotContain("EGE-MOTOR", "BORNOVA-MOTO", "PLATFORM"));
        }

        @Test
        void onlyPlatformCanCreateOrganizations() {
            as(ANADOLU_ADMIN).post().uri("/api/v1/admin/organizations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("type", "DEALER", "code", "YENI-BAYI", "name", "Yeni Bayi"))
                    .exchange()
                    .expectStatus().isForbidden();
        }
    }

    @Nested
    class UserLifecycle {

        @Test
        void createUserThenChangeRolesAndPermissionsTakesEffectImmediately() {
            // 1) Bayi sahibi teknisyen rolüyle yeni kullanıcı açar (Keycloak çağrısı sahte adapter'a gider).
            String username = "test." + UUID.randomUUID().toString().substring(0, 8);
            UUID userId = createUser(KADIKOY_OWNER, username, ORG_KADIKOY, ROLE_TECHNICIAN);
            assertThat(identityProvider.created).containsKey(userId);

            // 2) Kullanıcının ilk /me çağrısı: yetkiler hesaplanıp Redis'e yazılır.
            assertThat(menuOf(userId)).doesNotContain("REPORTS");

            // 3) Platform yöneticisi yeni bir bayi rolü açar, rapor yetkisi verir.
            String roleCode = "ANALYST_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            Map<?, ?> role = as(PLATFORM_ADMIN).post().uri("/api/v1/admin/roles")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("code", roleCode, "name", "Analist", "organizationType", "DEALER"))
                    .exchange().expectStatus().isCreated()
                    .returnResult(Map.class).getResponseBody();
            UUID roleId = UUID.fromString((String) role.get("id"));
            role = updateRole(roleId, ((Number) role.get("version")).longValue(), Map.of("REPORTS", "VIEW"));

            // 4) Bayi sahibi kullanıcıya bu rolü de verir → kullanıcı cache'i temizlenir, yetki ANINDA görünür.
            as(KADIKOY_OWNER).put().uri("/api/v1/admin/users/{id}/roles", userId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("roleIds", List.of(ROLE_TECHNICIAN, roleId)))
                    .exchange().expectStatus().isOk();
            assertThat(menuOf(userId)).contains("REPORTS");

            // 5) Rolün yetkisi değişir → tüm principal cache'i temizlenir, yine anında görünür.
            updateRole(roleId, ((Number) role.get("version")).longValue(), Map.of("REPORTS", "VIEW", "ACCOUNTING_INVOICES", "VIEW"));
            assertThat(menuOf(userId)).contains("ACCOUNTING_INVOICES");

            // 6) Kullanıcı pasif yapılır → elindeki geçerli token da artık çalışmaz.
            as(KADIKOY_OWNER).put().uri("/api/v1/admin/users/{id}/active", userId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("active", false))
                    .exchange().expectStatus().isNoContent();
            as(userId).get().uri("/api/v1/me").exchange().expectStatus().isUnauthorized();
            assertThat(identityProvider.disabled).contains(userId);
        }

        @Test
        void staleRoleVersionIsRejectedWithConflict() {
            String roleCode = "STALE_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            Map<?, ?> role = as(PLATFORM_ADMIN).post().uri("/api/v1/admin/roles")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("code", roleCode, "name", "Eski", "organizationType", "DEALER"))
                    .exchange().expectStatus().isCreated()
                    .returnResult(Map.class).getResponseBody();
            UUID roleId = UUID.fromString((String) role.get("id"));
            long version = ((Number) role.get("version")).longValue();

            updateRole(roleId, version, Map.of("REPORTS", "VIEW"));          // ilk yönetici kaydeder
            as(PLATFORM_ADMIN).put().uri("/api/v1/admin/roles/{id}", roleId)  // ikinci yönetici eski sürümle
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("name", "Eski", "version", version, "permissions", Map.of()))
                    .exchange()
                    .expectStatus().isEqualTo(409)
                    .expectBody().jsonPath("$.code").isEqualTo("concurrency.conflict");
        }

        @Test
        void systemRolesCannotBeDeleted() {
            as(PLATFORM_ADMIN).delete().uri("/api/v1/admin/roles/{id}", ROLE_TECHNICIAN).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("role.system-not-deletable");
        }

        @Test
        void invalidRequestReturnsFieldErrors() {
            as(KADIKOY_OWNER).post().uri("/api/v1/admin/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", "A B", "fullName", "Tek", "email", "x",
                            "organizationId", ORG_KADIKOY, "roleIds", List.of(), "temporaryPassword", "123"))
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("validation.failed")
                    .jsonPath("$.errors[*].field").value(fields -> assertThat((List<String>) fields)
                            .contains("username", "fullName", "email", "roleIds", "temporaryPassword"));
        }
    }

    private UUID createUser(UUID actor, String username, UUID orgId, UUID roleId) {
        Map<?, ?> body = as(actor).post().uri("/api/v1/admin/users")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "fullName", "Test Kullanıcı", "email", username + "@test.local",
                        "organizationId", orgId, "roleIds", List.of(roleId), "temporaryPassword", "Gecici123!"))
                .exchange()
                .expectStatus().isCreated()
                .returnResult(Map.class).getResponseBody();
        return UUID.fromString((String) body.get("id"));
    }

    private Map<?, ?> updateRole(UUID roleId, long version, Map<String, String> permissions) {
        return as(PLATFORM_ADMIN).put().uri("/api/v1/admin/roles/{id}", roleId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Analist", "version", version, "permissions", permissions))
                .exchange().expectStatus().isOk()
                .returnResult(Map.class).getResponseBody();
    }

    @SuppressWarnings("unchecked")
    private List<String> menuOf(UUID userId) {
        Map<?, ?> me = as(userId).get().uri("/api/v1/me").exchange()
                .expectStatus().isOk()
                .returnResult(Map.class).getResponseBody();
        return ((List<Map<String, Object>>) me.get("menu")).stream().map(m -> (String) m.get("code")).toList();
    }

    private RestTestClient as(UUID userId) {
        return http.mutate().defaultHeader("Authorization", "Bearer " + TestSecurityConfig.tokenFor(userId)).build();
    }
}
