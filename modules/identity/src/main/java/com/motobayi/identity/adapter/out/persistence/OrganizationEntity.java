package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.domain.Organization;
import com.motobayi.shared.domain.OrganizationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "organization")
class OrganizationEntity {

    @Id
    private UUID id;
    @Enumerated(EnumType.STRING)
    private OrganizationType type;
    private String code;
    private String name;
    @Column(name = "tax_number")
    private String taxNumber;
    private String city;
    private boolean active;
    /** null → yeni kayıt (Spring Data, ID'yi biz verdiğimiz için yeniliği bu alandan anlar). */
    @Version
    private Long version;

    protected OrganizationEntity() {
    }

    static OrganizationEntity from(Organization o) {
        OrganizationEntity e = new OrganizationEntity();
        e.id = o.id();
        e.type = o.type();
        e.code = o.code();
        e.name = o.name();
        e.taxNumber = o.taxNumber();
        e.city = o.city();
        e.active = o.active();
        return e;
    }

    Organization toDomain() {
        return new Organization(id, type, code, name, taxNumber, city, active);
    }
}
