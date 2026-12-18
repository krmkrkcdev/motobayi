package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.application.port.WarehouseRepository;
import com.motobayi.inventory.domain.Warehouse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
class JdbcWarehouseRepository implements WarehouseRepository {

    private final JdbcClient jdbc;

    JdbcWarehouseRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Warehouse> findById(UUID id) {
        return jdbc.sql("select * from warehouse where id = ?").param(id).query((rs, n) -> Rows.warehouse(rs, "")).optional();
    }

    @Override
    public List<Warehouse> findByOrganizations(Collection<UUID> organizationIdsOrNull) {
        if (organizationIdsOrNull == null) {
            return jdbc.sql("select * from warehouse order by name").query((rs, n) -> Rows.warehouse(rs, "")).list();
        }
        if (organizationIdsOrNull.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("select * from warehouse where organization_id in (:ids) order by central desc, name")
                .param("ids", organizationIdsOrNull)
                .query((rs, n) -> Rows.warehouse(rs, "")).list();
    }

    @Override
    public boolean codeExists(UUID organizationId, String code) {
        return jdbc.sql("select exists (select 1 from warehouse where organization_id = ? and code = ?)")
                .params(organizationId, code).query(Boolean.class).single();
    }

    @Override
    public void save(Warehouse w) {
        jdbc.sql("""
                        insert into warehouse (id, organization_id, code, name, central, active) values (?, ?, ?, ?, ?, ?)
                        on conflict (id) do update set name = excluded.name, active = excluded.active""")
                .params(w.id(), w.organizationId(), w.code(), w.name(), w.central(), w.active()).update();
    }
}
