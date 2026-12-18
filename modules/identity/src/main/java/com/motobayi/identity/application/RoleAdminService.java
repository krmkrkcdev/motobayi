package com.motobayi.identity.application;

import com.motobayi.identity.application.port.PageRepository;
import com.motobayi.identity.application.port.RoleRepository;
import com.motobayi.identity.application.port.UserRepository;
import com.motobayi.identity.domain.Page;
import com.motobayi.identity.domain.PermissionLevel;
import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Roller ve rol → sayfa yetkileri. Yalnızca platform yöneticileri kullanır (ADMIN_ROLES platforma özel). */
@Service
public class RoleAdminService {

    private final RoleRepository roles;
    private final PageRepository pages;
    private final UserRepository users;

    public RoleAdminService(RoleRepository roles, PageRepository pages, UserRepository users) {
        this.roles = roles;
        this.pages = pages;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<Role> list(OrganizationType typeOrNull) {
        return roles.findAll(typeOrNull);
    }

    @Transactional(readOnly = true)
    public List<Page> pages() {
        return pages.findAll();
    }

    @Transactional
    public Role create(String code, String name, OrganizationType type) {
        if (roles.existsByCode(code)) {
            throw new DomainException("role.code-taken", "Bu kodla bir rol zaten var: " + code);
        }
        Role role = Role.create(code, name, type);
        roles.save(role);
        return role;
    }

    /**
     * Rolün adını ve yetkilerini günceller.
     *
     * <p>{@code expectedVersion}: istemcinin ekranı açtığında gördüğü sürüm. Arada başka bir yönetici
     * aynı rolü kaydettiyse sürüm farklıdır ve değişikliği reddederiz (kayıp güncelleme / lost update önlemi).
     *
     * <p>{@code allEntries = true}: bu role sahip tüm kullanıcıların yetkisi değişti; hangi kullanıcıların
     * etkilendiğini tek tek bulmak yerine tüm principal cache'ini temizliyoruz (nadir bir işlem).
     */
    @Transactional
    @CacheEvict(cacheNames = PrincipalService.CACHE, allEntries = true)
    public Role update(UUID roleId, long expectedVersion, String name, Map<String, PermissionLevel> permissionsByPageCode) {
        Role role = roles.findById(roleId).orElseThrow(() -> new NotFoundException("role", roleId));
        if (role.version() != expectedVersion) {
            throw new ConcurrencyConflictException("Rol", role.code());
        }
        Map<String, Page> pagesByCode = pages.findAll().stream()
                .collect(Collectors.toMap(Page::code, Function.identity()));
        Map<Page, PermissionLevel> resolved = new HashMap<>();
        permissionsByPageCode.forEach((code, level) -> {
            Page page = pagesByCode.get(code);
            if (page == null) {
                throw new DomainException("page.unknown", "Tanımsız sayfa: " + code);
            }
            resolved.put(page, level);
        });
        role.rename(name);
        role.replacePermissions(resolved);
        roles.save(role);
        return roles.findById(roleId).orElseThrow();
    }

    @Transactional
    public void delete(UUID roleId) {
        Role role = roles.findById(roleId).orElseThrow(() -> new NotFoundException("role", roleId));
        role.ensureDeletable(users.countByRole(roleId));
        roles.delete(role);
    }
}
