package com.motobayi.identity.application.port;

import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.OrganizationType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleRepository {

    List<Role> findAll(OrganizationType typeOrNull);

    List<Role> findAllById(Collection<UUID> ids);

    Optional<Role> findById(UUID id);

    boolean existsByCode(String code);

    void save(Role role);

    void delete(Role role);
}
