package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Set;
import java.util.UUID;

/**
 * Stok için kiracı kuralları.
 * <ul>
 *   <li>Her organizasyon kendi depolarında işlem yapar (giriş, transfer, rezervasyon).</li>
 *   <li>Distribütör bağlı bayilerin stoğunu <b>görür</b>, ama yalnızca kendi parçalarının <b>adedini</b>;
 *       maliyet bayinin ticari sırrıdır.</li>
 *   <li>Platform her şeyi görür, işlem yapmaz.</li>
 * </ul>
 */
public record InventoryScope(OrganizationType organizationType, UUID organizationId, Set<UUID> linkedOrganizationIds) {

    public boolean canView(UUID ownerOrganizationId) {
        return organizationType == OrganizationType.PLATFORM
                || organizationId.equals(ownerOrganizationId)
                || (organizationType == OrganizationType.DISTRIBUTOR && linkedOrganizationIds.contains(ownerOrganizationId));
    }

    public void requireCanView(UUID ownerOrganizationId) {
        if (!canView(ownerOrganizationId)) {
            throw new ForbiddenException("inventory.not-visible", "Bu organizasyonun stoğunu göremezsiniz");
        }
    }

    public void requireOwner(UUID ownerOrganizationId) {
        if (!organizationId.equals(ownerOrganizationId) || organizationType == OrganizationType.PLATFORM) {
            throw new ForbiddenException("inventory.not-owner", "Yalnızca kendi depolarınızda işlem yapabilirsiniz");
        }
    }

    /** Maliyet/değer bilgisi yalnızca deponun sahibine ve platforma gösterilir. */
    public boolean seesCost(UUID ownerOrganizationId) {
        return organizationType == OrganizationType.PLATFORM || organizationId.equals(ownerOrganizationId);
    }

    /**
     * Başkasının deposuna bakan distribütör yalnızca kendi parçalarını görür
     * (bayinin diğer distribütörden aldığı parçalar onu ilgilendirmez).
     */
    public boolean canSeePart(UUID ownerOrganizationId, UUID partDistributorId) {
        return organizationType != OrganizationType.DISTRIBUTOR
                || organizationId.equals(ownerOrganizationId)
                || organizationId.equals(partDistributorId);
    }

    public void requireDistributor() {
        if (organizationType != OrganizationType.DISTRIBUTOR) {
            throw new ForbiddenException("inventory.distributor-only", "Bu işlemi yalnızca distribütör yapabilir");
        }
    }
}
