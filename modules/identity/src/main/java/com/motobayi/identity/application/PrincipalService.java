package com.motobayi.identity.application;

import com.motobayi.identity.api.CurrentUser;
import com.motobayi.identity.application.port.OrganizationRepository;
import com.motobayi.identity.application.port.RoleRepository;
import com.motobayi.identity.application.port.UserRepository;
import com.motobayi.identity.domain.AppUser;
import com.motobayi.identity.domain.EffectivePermissions;
import com.motobayi.identity.domain.Organization;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * JWT'deki kullanıcı ID'sinden (sub) uygulama kullanıcısını, organizasyonunu ve yetkilerini çözer.
 *
 * <p>Bu bilgi HER istekte gerekir ve nadiren değişir; bu yüzden Redis'te önbelleklenir.
 * Yetki ya da rol değiştiğinde ilgili servisler cache'i temizler ({@code @CacheEvict}).
 * Uygulama birden fazla kopya (replika) çalıştığında da tüm kopyalar aynı Redis'i gördüğü için
 * temizleme hepsine aynı anda yansır. Yerel (JVM içi) bir cache'te bu sağlanamazdı.
 */
@Service
public class PrincipalService {

    public static final String CACHE = "principals";

    private final UserRepository users;
    private final OrganizationRepository organizations;
    private final RoleRepository roles;

    public PrincipalService(UserRepository users, OrganizationRepository organizations, RoleRepository roles) {
        this.users = users;
        this.organizations = organizations;
        this.roles = roles;
    }

    /** @return kullanıcı yoksa ya da kendisi veya organizasyonu pasifse {@code null} (null cache'lenmez). */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CACHE, key = "#userId", unless = "#result == null")
    public CurrentUser load(UUID userId) {
        Optional<AppUser> user = users.findById(userId).filter(AppUser::active);
        if (user.isEmpty()) {
            return null;
        }
        Optional<Organization> org = organizations.findById(user.get().organizationId()).filter(Organization::active);
        if (org.isEmpty()) {
            return null;
        }
        var permissions = EffectivePermissions.of(roles.findAllById(user.get().roleIds()));
        return new CurrentUser(
                user.get().id(),
                user.get().username(),
                user.get().fullName(),
                org.get().id(),
                org.get().type(),
                org.get().name(),
                Set.copyOf(organizations.linkedOrganizationIds(org.get())),
                Set.copyOf(permissions.toAuthorities()));
    }
}
