package com.motobayi.warranty.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Set;
import java.util.UUID;

/**
 * Garanti başvurusu için kiracı kuralları.
 * <ul>
 *   <li>Bayi kendi başvurularını görür ve gönderir.</li>
 *   <li>Distribütör yalnızca kendi markası ve kendi ağındaki bayilerin başvurularını görür ve karar verir.</li>
 *   <li>Platform her şeyi görür, işlem yapmaz.</li>
 * </ul>
 */
public record WarrantyScope(OrganizationType organizationType, UUID organizationId, Set<UUID> linkedOrganizationIds) {

    public boolean canView(WarrantyClaim c) {
        return switch (organizationType) {
            case PLATFORM -> true;
            case DEALER -> organizationId.equals(c.dealerId());
            case DISTRIBUTOR -> organizationId.equals(c.distributorId()) && linkedOrganizationIds.contains(c.dealerId());
        };
    }

    public void requireCanView(WarrantyClaim c) {
        if (!canView(c)) {
            throw new ForbiddenException("claim.not-visible", "Bu başvuruyu göremezsiniz");
        }
    }

    public void requireDealerOwner(WarrantyClaim c) {
        if (organizationType != OrganizationType.DEALER || !organizationId.equals(c.dealerId())) {
            throw new ForbiddenException("claim.not-owner", "Bu işlemi yalnızca başvurunun bayisi yapabilir");
        }
    }

    public void requireDistributor(WarrantyClaim c) {
        if (organizationType != OrganizationType.DISTRIBUTOR || !organizationId.equals(c.distributorId())) {
            throw new ForbiddenException("claim.not-distributor", "Bu kararı yalnızca markanın distribütörü verebilir");
        }
    }
}
