package com.motobayi.identity.adapter.in.web;

import com.motobayi.identity.application.OrganizationView;
import com.motobayi.identity.application.UserView;
import com.motobayi.identity.domain.Page;
import com.motobayi.identity.domain.PermissionLevel;
import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.OrganizationType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * API sözleşmesi (istek/yanıt modelleri). Domain nesneleri doğrudan JSON'a çevrilmez:
 * böylece domain'i değiştirmek API'yi istemeden kırmaz ve iç alanlar dışarı sızmaz.
 */
final class Dtos {

    record PageDto(String code, String title, String path, String module, PermissionLevel maxLevel, boolean platformOnly) {
        static PageDto of(Page p) {
            return new PageDto(p.code(), p.title(), p.path(), p.module(), p.maxLevel(), p.platformOnly());
        }
    }

    record RoleDto(UUID id, String code, String name, OrganizationType organizationType, boolean system,
                   long version, Map<String, PermissionLevel> permissions) {
        static RoleDto of(Role r) {
            return new RoleDto(r.id(), r.code(), r.name(), r.organizationType(), r.system(), r.version(), r.permissions());
        }
    }

    record RoleRef(UUID id, String code, String name) {
        static RoleRef of(Role r) {
            return new RoleRef(r.id(), r.code(), r.name());
        }
    }

    record CreateRoleRequest(
            @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,49}$", message = "Büyük harf, rakam ve _ (3-50)") String code,
            @NotBlank @Size(max = 100) String name,
            @NotNull OrganizationType organizationType) {
    }

    record UpdateRoleRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull Long version,
            @NotNull Map<String, PermissionLevel> permissions) {
    }

    record UserDto(UUID id, String username, String fullName, String email, UUID organizationId,
                   String organizationName, boolean active, List<RoleRef> roles) {
        static UserDto of(UserView v) {
            var u = v.user();
            return new UserDto(u.id(), u.username(), u.fullName(), u.email(), u.organizationId(),
                    v.organizationName(), u.active(), v.roles().stream().map(RoleRef::of).toList());
        }
    }

    record CreateUserRequest(
            @NotBlank @Pattern(regexp = "^[a-z0-9._-]{3,50}$", message = "Küçük harf, rakam, nokta, tire (3-50)") String username,
            @NotBlank @Pattern(regexp = "^\\S+(\\s+\\S+)+$", message = "Ad ve soyad girin") @Size(max = 200) String fullName,
            @NotBlank @Email String email,
            @NotNull UUID organizationId,
            @NotEmpty Set<UUID> roleIds,
            @NotBlank @Size(min = 8, max = 64) String temporaryPassword) {
    }

    record AssignRolesRequest(@NotNull Set<UUID> roleIds) {
    }

    record SetActiveRequest(@NotNull Boolean active) {
    }

    record OrganizationDto(UUID id, OrganizationType type, String code, String name, String taxNumber,
                           String city, boolean active, Set<UUID> distributorIds) {
        static OrganizationDto of(OrganizationView v) {
            var o = v.organization();
            return new OrganizationDto(o.id(), o.type(), o.code(), o.name(), o.taxNumber(), o.city(), o.active(),
                    v.distributorIds());
        }
    }

    record CreateOrganizationRequest(
            @NotNull OrganizationType type,
            @NotBlank @Pattern(regexp = "^[A-Z0-9-]{2,30}$", message = "Büyük harf, rakam ve tire (2-30)") String code,
            @NotBlank @Size(max = 200) String name,
            @Pattern(regexp = "^(\\d{10,11})?$", message = "10-11 hane") String taxNumber,
            @Size(max = 80) String city,
            Set<UUID> distributorIds) {
    }

    record ReplaceDistributorsRequest(@NotNull Set<UUID> distributorIds) {
    }

    record MeResponse(Me user, Org organization, Map<String, PermissionLevel> permissions, List<PageDto> menu) {
        record Me(UUID id, String username, String fullName) {
        }

        record Org(UUID id, OrganizationType type, String name) {
        }
    }

    private Dtos() {
    }
}
