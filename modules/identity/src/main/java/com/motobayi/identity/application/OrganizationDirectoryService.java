package com.motobayi.identity.application;

import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.identity.application.port.OrganizationRepository;
import com.motobayi.identity.domain.Organization;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
class OrganizationDirectoryService implements OrganizationDirectory {

    private final OrganizationRepository organizations;

    OrganizationDirectoryService(OrganizationRepository organizations) {
        this.organizations = organizations;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationRef> findAll(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : organizations.findAllById(ids).stream().map(OrganizationDirectoryService::ref).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationRef> distributors() {
        return organizations.findAll(OrganizationType.DISTRIBUTOR).stream().map(OrganizationDirectoryService::ref).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> distributorsOf(UUID organizationId) {
        return organizations.findById(organizationId)
                .map(o -> switch (o.type()) {
                    case DISTRIBUTOR -> Set.of(o.id());
                    case DEALER -> Set.copyOf(organizations.linkedOrganizationIds(o));
                    case PLATFORM -> Set.<UUID>of();
                })
                .orElse(Set.of());
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> dealersOf(UUID distributorId) {
        return organizations.findById(distributorId)
                .filter(o -> o.type() == OrganizationType.DISTRIBUTOR)
                .map(o -> Set.copyOf(organizations.linkedOrganizationIds(o)))
                .orElse(Set.of());
    }

    private static OrganizationRef ref(Organization o) {
        return new OrganizationRef(o.id(), o.code(), o.name(), o.type(), o.taxNumber());
    }
}
