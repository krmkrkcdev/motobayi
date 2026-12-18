package com.motobayi.identity.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Uygulama kullanıcısı. {@code id}, Keycloak'taki kullanıcı ID'siyle (JWT {@code sub}) aynıdır;
 * şifre ve oturum Keycloak'tadır, organizasyon ve roller burada.
 */
public class AppUser {

    private final UUID id;
    private final String username;
    private final String fullName;
    private final String email;
    private final UUID organizationId;
    private boolean active;
    private final Set<UUID> roleIds;

    public AppUser(UUID id, String username, String fullName, String email, UUID organizationId,
                   boolean active, Set<UUID> roleIds) {
        this.id = Objects.requireNonNull(id);
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.organizationId = Objects.requireNonNull(organizationId);
        this.active = active;
        this.roleIds = new HashSet<>(roleIds);
    }

    public static AppUser register(UUID identityProviderId, String username, String fullName, String email,
                                   Organization organization, Collection<Role> roles) {
        AppUser user = new AppUser(identityProviderId, username, fullName, email, organization.id(), true, Set.of());
        user.assignRoles(roles, organization);
        return user;
    }

    /**
     * Rollerin organizasyona uygunluğunu kullanıcı nesnesi olmadan kontrol eder. Kullanıcı oluştururken
     * Keycloak'a gitmeden ÖNCE çağrılır: geçersiz istek için dış sistemde kayıt açıp geri silmeyelim.
     */
    public static void requireRolesFit(Collection<Role> roles, Organization organization) {
        for (Role role : roles) {
            if (role.organizationType() != organization.type()) {
                throw new DomainException("user.role-org-type-mismatch",
                        "'%s' rolü %s kullanıcılarına verilemez".formatted(role.name(), organization.type()));
            }
        }
    }

    /**
     * Rolleri değiştirir. Kural: rolün organizasyon türü, kullanıcının organizasyon türüyle aynı olmalı.
     * Böylece bir bayi sahibi kendi kullanıcısına "Platform Yöneticisi" veremez (yetki yükseltme koruması).
     */
    public void assignRoles(Collection<Role> roles, Organization organization) {
        if (!organization.id().equals(organizationId)) {
            throw new IllegalArgumentException("Kullanıcının organizasyonu ile verilen organizasyon farklı");
        }
        requireRolesFit(roles, organization);
        roleIds.clear();
        roles.forEach(r -> roleIds.add(r.id()));
    }

    public void activate() { active = true; }
    public void deactivate() { active = false; }

    public UUID id() { return id; }
    public String username() { return username; }
    public String fullName() { return fullName; }
    public String email() { return email; }
    public UUID organizationId() { return organizationId; }
    public boolean active() { return active; }
    public Set<UUID> roleIds() { return Collections.unmodifiableSet(roleIds); }
}
