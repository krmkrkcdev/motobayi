package com.motobayi.identity.api;

import java.util.Collection;
import java.util.List;

/**
 * Diğer modüllerin organizasyon adlarına erişim noktası. Ör. katalog, bayiye özel işçilik ücretinde
 * bayinin adını göstermek için bunu kullanır; identity'nin tablolarına doğrudan erişmez.
 */
public interface OrganizationDirectory {

    List<OrganizationRef> findAll(Collection<java.util.UUID> ids);

    List<OrganizationRef> distributors();

    /**
     * Organizasyonun çalıştığı distribütörler: bayi için bağlı distribütörleri, distribütör için kendisi.
     * Ör. stok transferinde "iki taraf da bu parçanın distribütörünün ağında mı?" kontrolü için.
     */
    java.util.Set<java.util.UUID> distributorsOf(java.util.UUID organizationId);

    /** Distribütöre bağlı bayiler. */
    java.util.Set<java.util.UUID> dealersOf(java.util.UUID distributorId);
}
