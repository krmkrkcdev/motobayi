package com.motobayi.service.domain;

import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Set;
import java.util.UUID;

/**
 * Servis kayıtları için kiracı kuralları.
 * <ul>
 *   <li>Bayi kendi iş emirlerini ve müşterilerini yönetir.</li>
 *   <li>Distribütör, bağlı bayilerinin <b>kendi markasına ait</b> iş emirlerini görür; müşterinin kişisel verisini görmez.</li>
 *   <li>Platform her şeyi görür, işlem yapmaz.</li>
 * </ul>
 */
public record ServiceScope(OrganizationType organizationType, UUID organizationId, Set<UUID> linkedOrganizationIds) {

    public boolean canView(WorkOrder wo) {
        return switch (organizationType) {
            case PLATFORM -> true;
            case DEALER -> organizationId.equals(wo.dealerId());
            case DISTRIBUTOR -> organizationId.equals(wo.distributorId()) && linkedOrganizationIds.contains(wo.dealerId());
        };
    }

    public void requireCanView(WorkOrder wo) {
        if (!canView(wo)) {
            throw new ForbiddenException("work-order.not-visible", "Bu iş emrini göremezsiniz");
        }
    }

    /** Değiştiren yalnızca iş emrinin bayisidir. */
    public void requireDealerOwner(UUID dealerId) {
        if (organizationType != OrganizationType.DEALER || !organizationId.equals(dealerId)) {
            throw new ForbiddenException("work-order.not-owner", "Bu işlemi yalnızca iş emrinin bayisi yapabilir");
        }
    }

    public UUID requireDealer() {
        if (organizationType != OrganizationType.DEALER) {
            throw new ForbiddenException("service.dealer-only", "Bu işlemi yalnızca bayi yapabilir");
        }
        return organizationId;
    }

    /** Müşteri kişisel verisi ve parça maliyeti yalnızca bayiye (ve platforma) gösterilir. */
    public boolean seesDealerPrivateData(UUID dealerId) {
        return organizationType == OrganizationType.PLATFORM || organizationId.equals(dealerId);
    }

    /** Ön onay kararını yalnızca iş emrindeki markanın distribütörü verir. */
    public void requireBrandDistributor(UUID distributorId) {
        if (organizationType != OrganizationType.DISTRIBUTOR || !organizationId.equals(distributorId)) {
            throw new ForbiddenException("work-order.not-distributor", "Bu kararı yalnızca markanın distribütörü verebilir");
        }
    }

    /** Markanın araçlarını (ve servis geçmişini) görebilir mi: o markayla çalışan bayi, markanın distribütörü, platform. */
    public boolean seesBrand(UUID distributorId) {
        return switch (organizationType) {
            case PLATFORM -> true;
            case DEALER -> linkedOrganizationIds.contains(distributorId);
            case DISTRIBUTOR -> organizationId.equals(distributorId);
        };
    }

    /** Bayi yalnızca çalıştığı distribütörlerin markalarındaki araçlara iş emri açabilir. */
    public void requireWorksWith(UUID distributorId) {
        if (!linkedOrganizationIds.contains(distributorId)) {
            throw new ForbiddenException("service.brand-not-served", "Bu markanın distribütörüyle çalışmıyorsunuz");
        }
    }
}
