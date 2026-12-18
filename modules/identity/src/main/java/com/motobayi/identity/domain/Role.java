package com.motobayi.identity.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Rol: sayfa → yetki seviyesi eşlemesi. Her rol tek bir organizasyon türüne aittir:
 * "Teknisyen" bir bayi rolüdür, distribütör kullanıcısına verilemez.
 *
 * <p>Sistem rolleri (migration ile gelenler) silinemez ama yetkileri admin tarafından değiştirilebilir.
 */
public class Role {

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{2,49}$");

    private final UUID id;
    private final String code;
    private String name;
    private final OrganizationType organizationType;
    private final boolean system;
    private final Map<String, PermissionLevel> permissions;
    private final long version;

    public Role(UUID id, String code, String name, OrganizationType organizationType, boolean system,
                Map<String, PermissionLevel> permissions, long version) {
        this.id = Objects.requireNonNull(id);
        this.code = code;
        this.name = name;
        this.organizationType = Objects.requireNonNull(organizationType);
        this.system = system;
        this.permissions = new HashMap<>(permissions);
        this.version = version;
    }

    public static Role create(String code, String name, OrganizationType organizationType) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new DomainException("role.invalid-code",
                    "Rol kodu büyük harf, rakam ve alt çizgiden oluşmalı (3-50 karakter): " + code);
        }
        if (name == null || name.isBlank()) {
            throw new DomainException("role.name-required", "Rol adı zorunlu");
        }
        return new Role(UUID.randomUUID(), code, name.trim(), organizationType, false, Map.of(), 0);
    }

    /**
     * Rolün tüm yetkilerini verilen eşlemeyle değiştirir. Her atama iki kurala uymalı:
     * seviye sayfanın izin verdiği en yüksek seviyeyi aşamaz ve platforma özel sayfalar
     * yalnızca platform rollerine verilebilir.
     */
    public void replacePermissions(Map<Page, PermissionLevel> newPermissions) {
        Map<String, PermissionLevel> validated = new HashMap<>();
        newPermissions.forEach((page, level) -> {
            if (!page.maxLevel().includes(level)) {
                throw new DomainException("role.level-not-allowed",
                        "'%s' sayfası için en fazla %s verilebilir".formatted(page.title(), page.maxLevel()));
            }
            if (page.platformOnly() && organizationType != OrganizationType.PLATFORM) {
                throw new DomainException("role.platform-only-page",
                        "'%s' sayfası yalnızca platform rollerine verilebilir".formatted(page.title()));
            }
            validated.put(page.code(), level);
        });
        permissions.clear();
        permissions.putAll(validated);
    }

    public void rename(String newName) {
        if (newName == null || newName.isBlank()) {
            throw new DomainException("role.name-required", "Rol adı zorunlu");
        }
        this.name = newName.trim();
    }

    public void ensureDeletable(long assignedUserCount) {
        if (system) {
            throw new DomainException("role.system-not-deletable", "Sistem rolleri silinemez: " + code);
        }
        if (assignedUserCount > 0) {
            throw new DomainException("role.in-use",
                    "Rol %d kullanıcıya atanmış; önce kullanıcılardan kaldırın".formatted(assignedUserCount));
        }
    }

    public UUID id() { return id; }
    public String code() { return code; }
    public String name() { return name; }
    public OrganizationType organizationType() { return organizationType; }
    public boolean system() { return system; }
    public Map<String, PermissionLevel> permissions() { return Collections.unmodifiableMap(permissions); }
    public long version() { return version; }
}
