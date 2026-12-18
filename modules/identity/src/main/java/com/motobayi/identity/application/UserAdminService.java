package com.motobayi.identity.application;

import com.motobayi.identity.application.port.IdentityProviderPort;
import com.motobayi.identity.application.port.IdentityProviderPort.NewIdentity;
import com.motobayi.identity.application.port.OrganizationRepository;
import com.motobayi.identity.application.port.RoleRepository;
import com.motobayi.identity.application.port.UserRepository;
import com.motobayi.identity.domain.Actor;
import com.motobayi.identity.domain.AppUser;
import com.motobayi.identity.domain.Organization;
import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kullanıcı yönetimi. Platform yöneticisi tüm kullanıcıları, distribütör/bayi yöneticisi yalnızca
 * kendi organizasyonunun kullanıcılarını yönetir.
 */
@Service
public class UserAdminService {

    private static final Logger log = LoggerFactory.getLogger(UserAdminService.class);

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final RoleRepository roles;
    private final IdentityProviderPort identityProvider;

    public UserAdminService(UserRepository users, OrganizationRepository organizations,
                            RoleRepository roles, IdentityProviderPort identityProvider) {
        this.users = users;
        this.organizations = organizations;
        this.roles = roles;
        this.identityProvider = identityProvider;
    }

    @Transactional(readOnly = true)
    public PageResult<UserView> search(Actor actor, UUID organizationIdOrNull, String text, PageQuery page) {
        UUID scope = organizationIdOrNull;
        if (!actor.isPlatform()) {
            if (scope != null && !scope.equals(actor.organizationId())) {
                throw new ForbiddenException("access.other-organization", "Başka bir organizasyonun kullanıcılarını göremezsiniz");
            }
            scope = actor.organizationId();
        }
        PageResult<AppUser> result = users.search(scope, text, page);
        return toViews(result);
    }

    @Transactional(readOnly = true)
    public List<Role> assignableRoles(Actor actor, UUID organizationId) {
        actor.requireCanManageUsersOf(organizationId);
        Organization org = organization(organizationId);
        return roles.findAll(org.type());
    }

    /**
     * Kullanıcıyı önce Keycloak'ta, sonra veritabanında oluşturur.
     *
     * <p>İki sistem tek bir transaction'da birleşemez. Veritabanı kaydı başarısız olursa Keycloak'ta
     * açılan kullanıcıyı geri sileriz (telafi işlemi / compensating action). Tüm doğrulamaları
     * Keycloak'a gitmeden önce yapıyoruz ki bu durum yalnızca beklenmeyen hatalarda yaşansın.
     */
    @Transactional
    public UserView create(Actor actor, CreateUserCommand command) {
        actor.requireCanManageUsersOf(command.organizationId());
        Organization org = organization(command.organizationId());
        List<Role> assigned = rolesById(command.roleIds());
        AppUser.requireRolesFit(assigned, org);
        if (users.existsByUsername(command.username())) {
            throw new DomainException("user.username-taken", "Bu kullanıcı adı kullanılıyor: " + command.username());
        }

        String[] names = splitName(command.fullName());
        UUID id = identityProvider.createUser(new NewIdentity(
                command.username(), command.email(), names[0], names[1], command.temporaryPassword()));
        try {
            AppUser user = AppUser.register(id, command.username(), command.fullName().trim(), command.email(), org, assigned);
            users.save(user);
            return new UserView(user, org.name(), assigned);
        } catch (RuntimeException e) {
            log.warn("Kullanıcı veritabanına yazılamadı, Keycloak kaydı geri alınıyor: {}", command.username(), e);
            identityProvider.deleteUser(id);
            throw e;
        }
    }

    @Transactional
    @CacheEvict(cacheNames = PrincipalService.CACHE, key = "#userId")
    public UserView assignRoles(Actor actor, UUID userId, Set<UUID> roleIds) {
        AppUser user = user(userId);
        actor.requireCanManageUsersOf(user.organizationId());
        Organization org = organization(user.organizationId());
        List<Role> assigned = rolesById(roleIds);
        user.assignRoles(assigned, org);
        users.save(user);
        return new UserView(user, org.name(), assigned);
    }

    @Transactional
    @CacheEvict(cacheNames = PrincipalService.CACHE, key = "#userId")
    public void setActive(Actor actor, UUID userId, boolean active) {
        AppUser user = user(userId);
        actor.requireCanManageUsersOf(user.organizationId());
        if (!active && user.id().equals(actor.userId())) {
            throw new DomainException("user.cannot-deactivate-self", "Kendi hesabınızı pasif yapamazsınız");
        }
        if (active) user.activate(); else user.deactivate();
        users.save(user);
        // Keycloak'ta da girişi kapat/aç. Burada hata olursa exception transaction'ı geri alır;
        // iki sistem tutarsız kalmaz.
        identityProvider.setEnabled(userId, active);
    }

    private PageResult<UserView> toViews(PageResult<AppUser> page) {
        // N+1 önlemi: sayfadaki tüm kullanıcıların organizasyon ve rollerini İKİ sorguda çekiyoruz,
        // kullanıcı başına ayrı sorgu atmıyoruz.
        Set<UUID> orgIds = page.content().stream().map(AppUser::organizationId).collect(Collectors.toSet());
        Set<UUID> roleIds = page.content().stream().flatMap(u -> u.roleIds().stream()).collect(Collectors.toSet());
        Map<UUID, Organization> orgs = organizations.findAllById(orgIds).stream()
                .collect(Collectors.toMap(Organization::id, Function.identity()));
        Map<UUID, Role> roleMap = roles.findAllById(roleIds).stream()
                .collect(Collectors.toMap(Role::id, Function.identity()));
        return page.map(u -> new UserView(u,
                orgs.get(u.organizationId()).name(),
                u.roleIds().stream().map(roleMap::get).toList()));
    }

    private List<Role> rolesById(Collection<UUID> ids) {
        Set<UUID> unique = new HashSet<>(ids);
        List<Role> found = roles.findAllById(unique);
        if (found.size() != unique.size()) {
            throw new DomainException("role.unknown", "Tanımsız rol seçildi");
        }
        return found;
    }

    private AppUser user(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("user", id));
    }

    private Organization organization(UUID id) {
        return organizations.findById(id).orElseThrow(() -> new NotFoundException("organization", id));
    }

    private static String[] splitName(String fullName) {
        String trimmed = fullName.trim();
        int i = trimmed.lastIndexOf(' ');
        return i < 0 ? new String[]{trimmed, ""} : new String[]{trimmed.substring(0, i), trimmed.substring(i + 1)};
    }

    public record CreateUserCommand(String username, String fullName, String email, UUID organizationId,
                                    Set<UUID> roleIds, String temporaryPassword) {
    }
}
