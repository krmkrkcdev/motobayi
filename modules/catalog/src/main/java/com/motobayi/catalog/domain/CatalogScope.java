package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Katalog için kiracı kuralları.
 *
 * <ul>
 *   <li>Katalogu yalnızca sahibi olan <b>distribütör</b> değiştirir.</li>
 *   <li>Bayi, çalıştığı distribütörlerin kataloğunu <b>okur</b>.</li>
 *   <li>Platform her şeyi okur ama değiştirmez (katalog distribütörün ticari verisidir).</li>
 * </ul>
 */
public record CatalogScope(OrganizationType organizationType, UUID organizationId, Set<UUID> linkedOrganizationIds) {

    /** @return okunabilir distribütörler; boş Optional = kısıt yok (platform). */
    public Optional<Set<UUID>> readableDistributors() {
        return switch (organizationType) {
            case PLATFORM -> Optional.empty();
            case DISTRIBUTOR -> Optional.of(Set.of(organizationId));
            case DEALER -> Optional.of(Set.copyOf(linkedOrganizationIds));
        };
    }

    public boolean canRead(UUID distributorId) {
        return readableDistributors().map(ids -> ids.contains(distributorId)).orElse(true);
    }

    public void requireCanRead(UUID distributorId) {
        if (!canRead(distributorId)) {
            throw new ForbiddenException("catalog.not-visible", "Bu distribütörün kataloğuna erişiminiz yok");
        }
    }

    public void requireCanWrite(UUID distributorId) {
        if (organizationType != OrganizationType.DISTRIBUTOR || !organizationId.equals(distributorId)) {
            throw new ForbiddenException("catalog.read-only", "Katalogu yalnızca sahibi olan distribütör değiştirebilir");
        }
    }

    /**
     * Tek bir distribütörün kataloğu üzerinde çalışan sorgular (işçilik, politika) için hedef distribütör.
     * İstekte belirtilmişse o (erişim kontrolüyle); belirtilmemişse distribütör kendisi, tek distribütörle
     * çalışan bayi o distribütör. Birden fazla seçenek varsa istemci seçmelidir.
     */
    public UUID resolveDistributor(UUID requestedOrNull) {
        if (requestedOrNull != null) {
            requireCanRead(requestedOrNull);
            return requestedOrNull;
        }
        if (organizationType == OrganizationType.DISTRIBUTOR) {
            return organizationId;
        }
        if (organizationType == OrganizationType.DEALER && linkedOrganizationIds.size() == 1) {
            return linkedOrganizationIds.iterator().next();
        }
        throw new DomainException("catalog.distributor-required", "Hangi distribütörün kataloğu olduğunu seçin");
    }

    /** Yazma işlemlerinde hedef distribütör: distribütör kullanıcısının kendisi. */
    public UUID ownDistributorId() {
        if (organizationType != OrganizationType.DISTRIBUTOR) {
            throw new ForbiddenException("catalog.read-only", "Katalogu yalnızca distribütörler değiştirebilir");
        }
        return organizationId;
    }

    /** Bayiye özel saat ücretleri: distribütör ve platform hepsini, bayi yalnızca kendisininkini görür. */
    public boolean canSeeDealerRate(UUID dealerId) {
        return organizationType != OrganizationType.DEALER || organizationId.equals(dealerId);
    }
}
