package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.application.port.MinimumStockRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

import static com.motobayi.inventory.adapter.out.persistence.Rows.uuid;

@Repository
class JdbcMinimumStockRepository implements MinimumStockRepository {

    private final JdbcClient jdbc;

    JdbcMinimumStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void upsert(UUID dealerId, UUID partId, UUID distributorId, int quantity) {
        jdbc.sql("""
                        insert into minimum_stock (dealer_id, part_id, distributor_id, quantity) values (?, ?, ?, ?)
                        on conflict (dealer_id, part_id) do update set quantity = excluded.quantity""")
                .params(dealerId, partId, distributorId, quantity).update();
    }

    @Override
    public void delete(UUID dealerId, UUID partId) {
        jdbc.sql("delete from minimum_stock where dealer_id = ? and part_id = ?").params(dealerId, partId).update();
    }

    @Override
    public List<MinimumStock> findByDealer(UUID dealerId) {
        return jdbc.sql("select * from minimum_stock where dealer_id = ?").param(dealerId)
                .query((rs, n) -> new MinimumStock(uuid(rs, "dealer_id"), uuid(rs, "part_id"), uuid(rs, "distributor_id"),
                        rs.getInt("quantity")))
                .list();
    }
}
