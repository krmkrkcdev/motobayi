package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.domain.Page;
import com.motobayi.identity.domain.PermissionLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/** Salt okunur referans veri: Hibernate kirli kontrol (dirty checking) yapmaz. */
@Entity
@Immutable
@Table(name = "page")
class PageEntity {

    @Id
    private String code;
    private String title;
    private String path;
    private String module;
    @Column(name = "sort_order")
    private int sortOrder;
    @Enumerated(EnumType.STRING)
    @Column(name = "max_level")
    private PermissionLevel maxLevel;
    @Column(name = "platform_only")
    private boolean platformOnly;

    protected PageEntity() {
    }

    Page toDomain() {
        return new Page(code, title, path, module, sortOrder, maxLevel, platformOnly);
    }
}
