package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.domain.PermissionLevel;
import com.motobayi.identity.domain.Role;
import com.motobayi.shared.domain.OrganizationType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "role")
class RoleEntity {

    @Id
    private UUID id;
    private String code;
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(name = "organization_type")
    private OrganizationType organizationType;
    private boolean system;
    /**
     * Optimistic locking: UPDATE ... WHERE version = ? ile yazılır. Yetki eşlemesi (alt koleksiyon)
     * değiştiğinde de Hibernate sürümü artırır; iki yöneticinin aynı rolü aynı anda kaydetmesinde
     * ikincisi hata alır.
     */
    @Version
    private Long version;

    @ElementCollection
    @CollectionTable(name = "role_page_permission", joinColumns = @JoinColumn(name = "role_id"))
    @MapKeyColumn(name = "page_code")
    @Column(name = "level")
    @Enumerated(EnumType.STRING)
    private Map<String, PermissionLevel> permissions = new HashMap<>();

    protected RoleEntity() {
    }

    static RoleEntity newFrom(Role r) {
        RoleEntity e = new RoleEntity();
        e.id = r.id();
        e.code = r.code();
        e.organizationType = r.organizationType();
        e.system = r.system();
        e.apply(r);
        return e;
    }

    void apply(Role r) {
        name = r.name();
        permissions.clear();
        permissions.putAll(r.permissions());
    }

    boolean isNew() {
        return version == null;
    }

    long version() {
        return version == null ? 0 : version;
    }

    Role toDomain() {
        return new Role(id, code, name, organizationType, system, permissions, version());
    }
}
