package com.motobayi.identity.application.port;

import com.motobayi.identity.domain.Organization;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface OrganizationRepository {

    Optional<Organization> findById(UUID id);

    List<Organization> findAll(OrganizationType typeOrNull);

    List<Organization> findAllById(Collection<UUID> ids);

    boolean existsByCode(String code);

    void save(Organization organization);

    /** Bayi için distribütörleri, distribütör için bayileri döner. */
    Set<UUID> linkedOrganizationIds(Organization organization);

    /** Bayi → distribütör ID'leri, tek sorguda (N+1 yerine). */
    Map<UUID, Set<UUID>> distributorIdsByDealer(Collection<UUID> dealerIds);

    void replaceDistributorsOfDealer(UUID dealerId, Set<UUID> distributorIds);
}
