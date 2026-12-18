package com.motobayi.identity.api;

import com.motobayi.shared.domain.OrganizationType;

import java.io.Serializable;
import java.util.Set;
import java.util.UUID;

/**
 * Oturumdaki kullanıcı: diğer modüllerin identity'den görebildiği tek kullanıcı modeli.
 *
 * <p>{@code Serializable}: Redis cache'inde saklanır (her istekte veritabanına gitmemek için).
 *
 * @param linkedOrganizationIds bayi için çalıştığı distribütörler; distribütör için bağlı bayileri;
 *                              platform için boş. Diğer modüller veri kapsamını bununla belirler.
 * @param authorities           "SAYFA:SEVİYE" biçiminde yetkiler, ör. {@code CATALOG_PARTS:EDIT}
 */
public record CurrentUser(
        UUID userId,
        String username,
        String fullName,
        UUID organizationId,
        OrganizationType organizationType,
        String organizationName,
        Set<UUID> linkedOrganizationIds,
        Set<String> authorities
) implements Serializable {

    public boolean has(String authority) {
        return authorities.contains(authority);
    }

    public boolean isPlatform() {
        return organizationType == OrganizationType.PLATFORM;
    }
}
