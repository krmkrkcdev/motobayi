package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.application.port.StockStore;
import com.motobayi.inventory.domain.FifoLot;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.inventory.domain.StockMovement;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.motobayi.inventory.adapter.out.persistence.Rows.instant;
import static com.motobayi.inventory.adapter.out.persistence.Rows.tl;
import static com.motobayi.inventory.adapter.out.persistence.Rows.ts;
import static com.motobayi.inventory.adapter.out.persistence.Rows.uuid;

/**
 * Stok defteri JPA yerine düz SQL ile yazıldı: işlemler satır kilidi ({@code FOR UPDATE}), çakışmada
 * eklemeyen INSERT ({@code ON CONFLICT DO NOTHING}) ve toplama sorgularından oluşuyor; bunları SQL'de
 * açıkça görmek, ORM'in ne ürettiğini tahmin etmekten daha güvenli.
 */
@Repository
class JdbcStockStore implements StockStore {

    private final JdbcClient jdbc;

    JdbcStockStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Key, StockBalance> lock(Collection<Key> keys) {
        Map<Key, StockBalance> locked = new LinkedHashMap<>();
        for (Key key : new TreeSet<>(keys)) {
            jdbc.sql("insert into stock_item (warehouse_id, part_id) values (?, ?) on conflict do nothing")
                    .params(key.warehouseId(), key.partId()).update();
            StockBalance balance = jdbc.sql("""
                            select on_hand, reserved from stock_item
                            where warehouse_id = ? and part_id = ? for update""")
                    .params(key.warehouseId(), key.partId())
                    .query((rs, n) -> new StockBalance(key.warehouseId(), key.partId(), rs.getInt("on_hand"), rs.getInt("reserved")))
                    .single();
            locked.put(key, balance);
        }
        return locked;
    }

    @Override
    public void save(StockBalance b) {
        jdbc.sql("update stock_item set on_hand = ?, reserved = ? where warehouse_id = ? and part_id = ?")
                .params(b.onHand(), b.reserved(), b.warehouseId(), b.partId()).update();
    }

    @Override
    public List<FifoLot> openLots(UUID warehouseId, UUID partId) {
        return jdbc.sql("""
                        select id, received_at, unit_cost, remaining from stock_lot
                        where warehouse_id = ? and part_id = ? and remaining > 0
                        order by received_at, id""")
                .params(warehouseId, partId)
                .query((rs, n) -> new FifoLot(uuid(rs, "id"), instant(rs, "received_at"), tl(rs.getBigDecimal("unit_cost")), rs.getInt("remaining")))
                .list();
    }

    @Override
    public void updateRemaining(Collection<FifoLot> lots) {
        for (FifoLot lot : lots) {
            jdbc.sql("update stock_lot set remaining = ? where id = ?").params(lot.remaining(), lot.id()).update();
        }
    }

    @Override
    public void insertLot(UUID warehouseId, UUID partId, FifoLot lot, String sourceType, UUID sourceId) {
        jdbc.sql("""
                        insert into stock_lot (id, warehouse_id, part_id, received_at, unit_cost, quantity, remaining, source_type, source_id)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(lot.id(), warehouseId, partId, ts(lot.receivedAt()), lot.unitCost().amount(), lot.remaining(),
                        lot.remaining(), sourceType, sourceId)
                .update();
    }

    @Override
    public void record(StockMovement m) {
        jdbc.sql("""
                        insert into stock_movement (id, warehouse_id, part_id, type, quantity, total_cost, occurred_at,
                                                    reference_type, reference_id, reference_no, user_id)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(m.id(), m.warehouseId(), m.partId(), m.type().name(), m.quantity(), m.totalCost().amount(),
                        ts(m.occurredAt()), m.referenceType(), m.referenceId(), m.referenceNo(), m.userId())
                .update();
    }

    @Override
    public List<StockRow> stockOf(UUID warehouseId) {
        return jdbc.sql("""
                        select i.part_id, i.on_hand, i.reserved, coalesce(sum(l.remaining * l.unit_cost), 0) as value
                        from stock_item i
                        left join stock_lot l on l.warehouse_id = i.warehouse_id and l.part_id = i.part_id and l.remaining > 0
                        where i.warehouse_id = ?
                        group by i.part_id, i.on_hand, i.reserved""")
                .param(warehouseId)
                .query((rs, n) -> new StockRow(uuid(rs, "part_id"), rs.getInt("on_hand"), rs.getInt("reserved"), tl(rs.getBigDecimal("value"))))
                .list();
    }

    @Override
    public Map<UUID, Integer> onHandByPart(UUID organizationId) {
        return jdbc.sql("""
                        select i.part_id, sum(i.on_hand) as total
                        from stock_item i join warehouse w on w.id = i.warehouse_id
                        where w.organization_id = ?
                        group by i.part_id""")
                .param(organizationId)
                .query((rs, n) -> Map.entry(uuid(rs, "part_id"), rs.getInt("total")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public PageResult<StockMovement> movements(UUID warehouseId, UUID partIdOrNull, PageQuery page) {
        String where = "where warehouse_id = :wh" + (partIdOrNull == null ? "" : " and part_id = :part");
        var params = new java.util.HashMap<String, Object>();
        params.put("wh", warehouseId);
        if (partIdOrNull != null) {
            params.put("part", partIdOrNull);
        }
        long total = jdbc.sql("select count(*) from stock_movement " + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<StockMovement> content = jdbc.sql("select * from stock_movement " + where
                        + " order by occurred_at desc, id limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> new StockMovement(uuid(rs, "id"), uuid(rs, "warehouse_id"), uuid(rs, "part_id"),
                        MovementType.valueOf(rs.getString("type")), rs.getInt("quantity"), tl(rs.getBigDecimal("total_cost")),
                        instant(rs, "occurred_at"), rs.getString("reference_type"), uuid(rs, "reference_id"),
                        rs.getString("reference_no"), uuid(rs, "user_id")))
                .list();
        return new PageResult<>(content, page.page(), page.size(), total);
    }
}
