package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.application.port.RoleRepository;
import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class RoleRepositoryAdapter implements RoleRepository {

    private final RoleJpa jpa;

    RoleRepositoryAdapter(RoleJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Role> findAll(OrganizationType type) {
        var entities = type == null ? jpa.findAllWithPermissions() : jpa.findAllWithPermissions(type);
        return entities.stream().map(RoleEntity::toDomain).toList();
    }

    @Override
    public List<Role> findAllById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : jpa.findAllWithPermissionsById(ids).stream().map(RoleEntity::toDomain).toList();
    }

    @Override
    public Optional<Role> findById(UUID id) {
        return jpa.findWithPermissionsById(id).map(RoleEntity::toDomain);
    }

    @Override
    public boolean existsByCode(String code) {
        return jpa.existsByCode(code);
    }

    @Override
    public void save(Role role) {
        RoleEntity entity = jpa.findWithPermissionsById(role.id()).orElse(null);
        if (entity == null) {
            entity = RoleEntity.newFrom(role);
        } else {
            if (entity.version() != role.version()) {
                throw new ConcurrencyConflictException("Rol", role.code());
            }
            entity.apply(role);
        }
        jpa.saveAndFlush(entity);
    }

    @Override
    public void delete(Role role) {
        jpa.deleteById(role.id());
    }
}
