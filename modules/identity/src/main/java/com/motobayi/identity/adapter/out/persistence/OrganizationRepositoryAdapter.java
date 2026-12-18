package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.application.port.OrganizationRepository;
import com.motobayi.identity.domain.Organization;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Organizasyonlar JPA ile, bayi ↔ distribütör bağlantı tablosu ise doğrudan SQL ile (JdbcClient).
 * Bağlantı tablosu kendi kimliği olmayan basit bir ilişki; onu entity yapmak ek fayda getirmezdi.
 */
@Repository
class OrganizationRepositoryAdapter implements OrganizationRepository {

    private final OrganizationJpa jpa;
    private final JdbcClient jdbc;

    OrganizationRepositoryAdapter(OrganizationJpa jpa, JdbcClient jdbc) {
        this.jpa = jpa;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Organization> findById(UUID id) {
        return jpa.findById(id).map(OrganizationEntity::toDomain);
    }

    @Override
    public List<Organization> findAll(OrganizationType type) {
        var entities = type == null ? jpa.findAllByOrderByTypeAscNameAsc() : jpa.findByTypeOrderByNameAsc(type);
        return entities.stream().map(OrganizationEntity::toDomain).toList();
    }

    @Override
    public List<Organization> findAllById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : jpa.findAllById(ids).stream().map(OrganizationEntity::toDomain).toList();
    }

    @Override
    public boolean existsByCode(String code) {
        return jpa.existsByCode(code);
    }

    @Override
    public void save(Organization organization) {
        jpa.saveAndFlush(OrganizationEntity.from(organization));
    }

    @Override
    public Set<UUID> linkedOrganizationIds(Organization organization) {
        String sql = switch (organization.type()) {
            case DEALER -> "select distributor_id from dealer_distributor where dealer_id = :id";
            case DISTRIBUTOR -> "select dealer_id from dealer_distributor where distributor_id = :id";
            case PLATFORM -> null;
        };
        if (sql == null) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql(sql).param("id", organization.id()).query(UUID.class).list());
    }

    @Override
    public Map<UUID, Set<UUID>> distributorIdsByDealer(Collection<UUID> dealerIds) {
        Map<UUID, Set<UUID>> result = new HashMap<>();
        if (dealerIds.isEmpty()) {
            return result;
        }
        jdbc.sql("select dealer_id, distributor_id from dealer_distributor where dealer_id in (:ids)")
                .param("ids", dealerIds)
                .query((rs, n) -> {
                    result.computeIfAbsent(rs.getObject(1, UUID.class), k -> new HashSet<>())
                            .add(rs.getObject(2, UUID.class));
                    return null;
                })
                .list();
        return result;
    }

    @Override
    public void replaceDistributorsOfDealer(UUID dealerId, Set<UUID> distributorIds) {
        jdbc.sql("delete from dealer_distributor where dealer_id = :dealer").param("dealer", dealerId).update();
        for (UUID distributorId : distributorIds) {
            jdbc.sql("insert into dealer_distributor (dealer_id, distributor_id) values (:dealer, :distributor)")
                    .param("dealer", dealerId)
                    .param("distributor", distributorId)
                    .update();
        }
    }
}
