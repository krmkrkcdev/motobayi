package com.motobayi.identity.domain;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Bir kullanıcının tüm rollerinden birleşen nihai yetkileri.
 *
 * <p>Birleştirme kuralı: aynı sayfa için en yüksek seviye kazanır.
 * Spring Security'ye "SAYFA:SEVİYE" biçiminde authority olarak verilir ve üst seviye alt seviyeleri
 * kapsar: EDIT alan kullanıcıya hem {@code CATALOG_PARTS:EDIT} hem {@code CATALOG_PARTS:VIEW} eklenir.
 * Böylece controller'da sadece {@code hasAuthority('CATALOG_PARTS:VIEW')} yazmak yeterlidir.
 */
public final class EffectivePermissions {

    private final Map<String, PermissionLevel> byPage;

    private EffectivePermissions(Map<String, PermissionLevel> byPage) {
        this.byPage = Map.copyOf(byPage);
    }

    public static EffectivePermissions of(Collection<Role> roles) {
        Map<String, PermissionLevel> merged = new HashMap<>();
        roles.forEach(role -> role.permissions().forEach((page, level) ->
                merged.merge(page, level, PermissionLevel::max)));
        return new EffectivePermissions(merged);
    }

    public Map<String, PermissionLevel> byPage() {
        return byPage;
    }

    public Set<String> toAuthorities() {
        Set<String> authorities = new LinkedHashSet<>();
        byPage.forEach((page, level) -> {
            for (PermissionLevel l : PermissionLevel.values()) {
                if (level.includes(l)) {
                    authorities.add(page + ":" + l.name());
                }
            }
        });
        return authorities;
    }
}
