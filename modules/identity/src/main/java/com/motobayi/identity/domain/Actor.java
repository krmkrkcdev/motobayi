package com.motobayi.identity.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.UUID;

/**
 * İşlemi yapan kişi, domain kuralları açısından. Kiracı (veri) bazlı yetki kuralları burada:
 * sayfa yetkisi "kullanıcılar ekranını kullanabilir mi?" sorusunu, bu sınıf ise
 * "bu organizasyonun kullanıcılarını yönetebilir mi?" sorusunu cevaplar.
 */
public record Actor(UUID userId, UUID organizationId, OrganizationType organizationType) {

    public boolean isPlatform() {
        return organizationType == OrganizationType.PLATFORM;
    }

    public void requirePlatform() {
        if (!isPlatform()) {
            throw new ForbiddenException("access.platform-only", "Bu işlemi yalnızca platform yöneticileri yapabilir");
        }
    }

    /** Platform herkesi; diğerleri yalnızca kendi organizasyonunun kullanıcılarını yönetir. */
    public void requireCanManageUsersOf(UUID targetOrganizationId) {
        if (!isPlatform() && !organizationId.equals(targetOrganizationId)) {
            throw new ForbiddenException("access.other-organization",
                    "Başka bir organizasyonun kullanıcılarını yönetemezsiniz");
        }
    }
}
