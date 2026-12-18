package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.shared.domain.OrganizationType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Spring Data arayüzleri. Paket dışına kapalı: uygulama katmanı bunları değil, port'ları görür. */
interface OrganizationJpa extends JpaRepository<OrganizationEntity, UUID> {

    List<OrganizationEntity> findAllByOrderByTypeAscNameAsc();

    List<OrganizationEntity> findByTypeOrderByNameAsc(OrganizationType type);

    boolean existsByCode(String code);
}

interface UserJpa extends JpaRepository<UserEntity, UUID>, JpaSpecificationExecutor<UserEntity> {

    boolean existsByUsername(String username);

    @Query("select count(u) from UserEntity u join u.roleIds r where r = :roleId")
    long countByRole(UUID roleId);
}

interface RoleJpa extends JpaRepository<RoleEntity, UUID> {

    /** EntityGraph: rollerle birlikte yetkiler de TEK sorguda (join) gelir; rol başına ek sorgu yok. */
    @EntityGraph(attributePaths = "permissions")
    @Query("select r from RoleEntity r order by r.organizationType, r.name")
    List<RoleEntity> findAllWithPermissions();

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from RoleEntity r where r.organizationType = :type order by r.name")
    List<RoleEntity> findAllWithPermissions(OrganizationType type);

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from RoleEntity r where r.id in :ids")
    List<RoleEntity> findAllWithPermissionsById(Collection<UUID> ids);

    @EntityGraph(attributePaths = "permissions")
    @Query("select r from RoleEntity r where r.id = :id")
    Optional<RoleEntity> findWithPermissionsById(UUID id);

    boolean existsByCode(String code);
}

interface PageJpa extends JpaRepository<PageEntity, String> {

    List<PageEntity> findAllByOrderBySortOrderAsc();
}
