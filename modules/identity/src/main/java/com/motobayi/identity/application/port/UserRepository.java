package com.motobayi.identity.application.port;

import com.motobayi.identity.domain.AppUser;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository {

    Optional<AppUser> findById(UUID id);

    PageResult<AppUser> search(UUID organizationIdOrNull, String textOrNull, PageQuery page);

    boolean existsByUsername(String username);

    long countByRole(UUID roleId);

    void save(AppUser user);
}
