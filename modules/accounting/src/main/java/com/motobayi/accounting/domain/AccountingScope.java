package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.UUID;

/**
 * Muhasebe kayıtlarının kiracı kuralı: her organizasyon yalnızca kendi defterini görür ve işler. Distribütör, bayinin
 * defterini görmez; kendisine kesilen faturanın aynası kendi defterindedir. Platform her şeyi görür, işlem yapmaz.
 */
public record AccountingScope(OrganizationType organizationType, UUID organizationId) {

    public boolean platform() {
        return organizationType == OrganizationType.PLATFORM;
    }

    /** Liste sorgularında sahip filtresi (platform: null = hepsi). */
    public UUID ownerFilter() {
        return platform() ? null : organizationId;
    }

    public void requireCanView(UUID ownerId) {
        if (!platform() && !organizationId.equals(ownerId)) {
            throw new ForbiddenException("accounting.not-visible", "Bu kaydı göremezsiniz");
        }
    }

    public void requireOwner(UUID ownerId) {
        if (platform() || !organizationId.equals(ownerId)) {
            throw new ForbiddenException("accounting.not-owner", "Bu kayıt üzerinde işlem yapamazsınız");
        }
    }

    public void requireBook() {
        if (platform()) {
            throw new ForbiddenException("accounting.platform-readonly", "Platform kullanıcıları muhasebe kaydı oluşturmaz");
        }
    }
}
