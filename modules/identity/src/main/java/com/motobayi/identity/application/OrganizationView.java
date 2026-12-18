package com.motobayi.identity.application;

import com.motobayi.identity.domain.Organization;

import java.util.Set;
import java.util.UUID;

/** Organizasyon + (bayi ise) çalıştığı distribütörler. */
public record OrganizationView(Organization organization, Set<UUID> distributorIds) {
}
