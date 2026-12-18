package com.motobayi.identity.application;

import com.motobayi.identity.application.port.OrganizationRepository;
import com.motobayi.identity.domain.Actor;
import com.motobayi.identity.domain.Organization;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Organizasyonlar ve bayi ↔ distribütör bağlantıları.
 *
 * <p>Görünürlük: platform hepsini; distribütör kendisini ve bağlı bayilerini; bayi kendisini ve
 * çalıştığı distribütörleri görür. Organizasyon açma ve bağlantı değiştirme yalnızca platformdadır.
 */
@Service
public class OrganizationAdminService {

    private final OrganizationRepository organizations;

    public OrganizationAdminService(OrganizationRepository organizations) {
        this.organizations = organizations;
    }

    @Transactional(readOnly = true)
    public List<OrganizationView> list(Actor actor, OrganizationType typeOrNull) {
        List<Organization> visible;
        if (actor.isPlatform()) {
            visible = organizations.findAll(typeOrNull);
        } else {
            Organization own = get(actor.organizationId());
            Set<UUID> ids = new HashSet<>(organizations.linkedOrganizationIds(own));
            ids.add(own.id());
            visible = organizations.findAllById(ids).stream()
                    .filter(o -> typeOrNull == null || o.type() == typeOrNull)
                    .toList();
        }
        Map<UUID, Set<UUID>> links = organizations.distributorIdsByDealer(
                visible.stream().filter(o -> o.type() == OrganizationType.DEALER).map(Organization::id).toList());
        return visible.stream()
                .map(o -> new OrganizationView(o, links.getOrDefault(o.id(), Set.of())))
                .toList();
    }

    @Transactional
    public OrganizationView create(Actor actor, OrganizationType type, String code, String name,
                                   String taxNumber, String city, Set<UUID> distributorIds) {
        actor.requirePlatform();
        if (organizations.existsByCode(code)) {
            throw new DomainException("organization.code-taken", "Bu kodla bir organizasyon var: " + code);
        }
        Organization org = Organization.create(type, code, name, taxNumber, city);
        organizations.save(org);
        Set<UUID> links = type == OrganizationType.DEALER ? linkDistributors(org, distributorIds) : Set.of();
        return new OrganizationView(org, links);
    }

    /** Bağlantılar değişince kullanıcıların "görebildiği organizasyonlar" değişir → principal cache temizlenir. */
    @Transactional
    @CacheEvict(cacheNames = PrincipalService.CACHE, allEntries = true)
    public OrganizationView replaceDistributors(Actor actor, UUID dealerId, Set<UUID> distributorIds) {
        actor.requirePlatform();
        Organization dealer = get(dealerId);
        return new OrganizationView(dealer, linkDistributors(dealer, distributorIds));
    }

    private Set<UUID> linkDistributors(Organization dealer, Set<UUID> distributorIds) {
        for (UUID id : distributorIds) {
            Organization.requireDealerDistributorPair(dealer, get(id));
        }
        organizations.replaceDistributorsOfDealer(dealer.id(), distributorIds);
        return Set.copyOf(distributorIds);
    }

    private Organization get(UUID id) {
        return organizations.findById(id).orElseThrow(() -> new NotFoundException("organization", id));
    }
}
