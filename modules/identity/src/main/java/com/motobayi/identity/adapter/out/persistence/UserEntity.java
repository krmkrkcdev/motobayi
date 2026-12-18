package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.domain.AppUser;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "app_user")
class UserEntity {

    @Id
    private UUID id;
    private String username;
    @Column(name = "full_name")
    private String fullName;
    private String email;
    @Column(name = "organization_id")
    private UUID organizationId;
    private boolean active;
    @Version
    private Long version;

    /**
     * Rol ID'leri. Role entity'sine ilişki ({@code @ManyToMany}) yerine sadece ID tutuyoruz:
     * kullanıcı aggregate'i rolü değil, rolün kimliğini bilir. Lazy yüklenir; liste ekranlarında
     * {@code hibernate.default_batch_fetch_size} sayesinde sayfa başına tek sorguda gelir.
     */
    @ElementCollection
    @CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role_id")
    private Set<UUID> roleIds = new HashSet<>();

    protected UserEntity() {
    }

    static UserEntity newFrom(AppUser u) {
        UserEntity e = new UserEntity();
        e.id = u.id();
        e.username = u.username();
        e.fullName = u.fullName();
        e.email = u.email();
        e.organizationId = u.organizationId();
        e.apply(u);
        return e;
    }

    void apply(AppUser u) {
        active = u.active();
        roleIds.clear();
        roleIds.addAll(u.roleIds());
    }

    AppUser toDomain() {
        return new AppUser(id, username, fullName, email, organizationId, active, roleIds);
    }
}
