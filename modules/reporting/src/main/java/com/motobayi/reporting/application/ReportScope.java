package com.motobayi.reporting.application;

import com.motobayi.shared.domain.OrganizationType;

import java.util.Set;
import java.util.UUID;

/**
 * Raporun kiracı kapsamı: bayi kendi verisini, distribütör bağlı bayilerinin kendisiyle ilgili verisini (iş emri ve
 * garanti kaydındaki distribütör), platform her şeyi görür. Ciro ise her organizasyonun kendi defterinden gelir.
 */
public record ReportScope(OrganizationType type, UUID organizationId, Set<UUID> linkedOrganizationIds) {

    public boolean platform() {
        return type == OrganizationType.PLATFORM;
    }

    public boolean distributor() {
        return type == OrganizationType.DISTRIBUTOR;
    }

    public boolean dealer() {
        return type == OrganizationType.DEALER;
    }
}
