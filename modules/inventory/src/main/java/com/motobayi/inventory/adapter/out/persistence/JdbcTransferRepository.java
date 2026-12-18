package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.application.port.TransferRepository;
import com.motobayi.inventory.domain.CostLayer;
import com.motobayi.inventory.domain.Transfer;
import com.motobayi.inventory.domain.TransferLine;
import com.motobayi.inventory.domain.TransferStatus;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import static com.motobayi.inventory.adapter.out.persistence.Rows.instant;
import static com.motobayi.inventory.adapter.out.persistence.Rows.tl;
import static com.motobayi.inventory.adapter.out.persistence.Rows.ts;
import static com.motobayi.inventory.adapter.out.persistence.Rows.uuid;

@Repository
class JdbcTransferRepository implements TransferRepository {

    private static final String SELECT = """
            select t.*,
                   f.id as f_id, f.organization_id as f_organization_id, f.code as f_code, f.name as f_name, f.central as f_central, f.active as f_active,
                   d.id as d_id, d.organization_id as d_organization_id, d.code as d_code, d.name as d_name, d.central as d_central, d.active as d_active
            from stock_transfer t
            join warehouse f on f.id = t.from_warehouse_id
            join warehouse d on d.id = t.to_warehouse_id
            """;

    private final JdbcClient jdbc;

    JdbcTransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long nextNumber() {
        return jdbc.sql("select nextval('transfer_number_seq')").query(Long.class).single();
    }

    @Override
    public void insert(Transfer t) {
        jdbc.sql("""
                        insert into stock_transfer (id, number, from_warehouse_id, to_warehouse_id, from_org_id, to_org_id, status,
                                                    note, created_by, created_at, closed_by, closed_at, version)
                        values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)""")
                .params(t.id(), t.number(), t.from().id(), t.to().id(), t.from().organizationId(), t.to().organizationId(),
                        t.status().name(), t.note(), t.createdBy(), ts(t.createdAt()), t.closedBy(), ts(t.closedAt()))
                .update();
        for (TransferLine line : t.lines()) {
            jdbc.sql("insert into stock_transfer_line (transfer_id, line_no, part_id, quantity, unit_price) values (?, ?, ?, ?, ?)")
                    .params(t.id(), line.lineNo(), line.partId(), line.quantity(),
                            line.unitPrice() == null ? null : line.unitPrice().amount())
                    .update();
            for (CostLayer layer : line.layers()) {
                jdbc.sql("insert into stock_transfer_layer (transfer_id, line_no, lot_id, quantity, unit_cost) values (?, ?, ?, ?, ?)")
                        .params(t.id(), line.lineNo(), layer.lotId(), layer.quantity(), layer.unitCost().amount())
                        .update();
            }
        }
    }

    @Override
    public void updateStatus(Transfer t) {
        int updated = jdbc.sql("""
                        update stock_transfer set status = ?, closed_by = ?, closed_at = ?, version = version + 1
                        where id = ? and version = ?""")
                .params(t.status().name(), t.closedBy(), ts(t.closedAt()), t.id(), t.version())
                .update();
        if (updated == 0) {
            throw new ConcurrencyConflictException("Transfer", t.number());
        }
    }

    @Override
    public Optional<Transfer> findById(UUID id) {
        return load(SELECT + " where t.id = ?", id);
    }

    @Override
    public Optional<Transfer> findByIdForUpdate(UUID id) {
        return load(SELECT + " where t.id = ? for update of t", id);
    }

    private Optional<Transfer> load(String sql, UUID id) {
        return jdbc.sql(sql).param(id).query(this::header).optional()
                .map(h -> h.withLines(lines(List.of(id), true).getOrDefault(id, List.of())));
    }

    @Override
    public PageResult<Transfer> page(Collection<UUID> organizationIdsOrNull, PageQuery page) {
        if (organizationIdsOrNull != null && organizationIdsOrNull.isEmpty()) {
            return new PageResult<>(List.of(), page.page(), page.size(), 0);
        }
        String where = organizationIdsOrNull == null ? "" : " where t.from_org_id in (:orgs) or t.to_org_id in (:orgs)";
        Map<String, Object> params = new HashMap<>();
        if (organizationIdsOrNull != null) {
            params.put("orgs", organizationIdsOrNull);
        }
        long total = jdbc.sql("select count(*) from stock_transfer t" + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<Header> headers = jdbc.sql(SELECT + where + " order by t.created_at desc, t.number desc limit :limit offset :offset")
                .params(params).query(this::header).list();
        Map<UUID, List<TransferLine>> lines = lines(headers.stream().map(h -> h.id).toList(), false);
        return new PageResult<>(headers.stream().map(h -> h.withLines(lines.getOrDefault(h.id, List.of()))).toList(),
                page.page(), page.size(), total);
    }

    /** Sayfadaki tüm transferlerin satırları tek sorguda (transfer başına sorgu yok). */
    private Map<UUID, List<TransferLine>> lines(List<UUID> transferIds, boolean withLayers) {
        if (transferIds.isEmpty()) {
            return Map.of();
        }
        Map<String, List<CostLayer>> layers = new HashMap<>();
        if (withLayers) {
            jdbc.sql("select * from stock_transfer_layer where transfer_id in (:ids)").param("ids", transferIds)
                    .query((rs, n) -> Map.entry(uuid(rs, "transfer_id") + "/" + rs.getInt("line_no"),
                            new CostLayer(uuid(rs, "lot_id"), rs.getInt("quantity"), tl(rs.getBigDecimal("unit_cost")))))
                    .list().forEach(e -> layers.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue()));
        }
        return jdbc.sql("select * from stock_transfer_line where transfer_id in (:ids) order by line_no").param("ids", transferIds)
                .query((rs, n) -> Map.entry(uuid(rs, "transfer_id"), new TransferLine(rs.getInt("line_no"), uuid(rs, "part_id"),
                        rs.getInt("quantity"), tl(rs.getBigDecimal("unit_price")),
                        layers.getOrDefault(uuid(rs, "transfer_id") + "/" + rs.getInt("line_no"), List.of()))))
                .list().stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    private Header header(ResultSet rs, int n) throws SQLException {
        return new Header(uuid(rs, "id"), rs.getString("number"), Rows.warehouse(rs, "f_"), Rows.warehouse(rs, "d_"),
                TransferStatus.valueOf(rs.getString("status")), rs.getString("note"), uuid(rs, "created_by"),
                instant(rs, "created_at"), instant(rs, "closed_at"), uuid(rs, "closed_by"), rs.getLong("version"));
    }

    private record Header(UUID id, String number, com.motobayi.inventory.domain.Warehouse from,
                          com.motobayi.inventory.domain.Warehouse to, TransferStatus status, String note, UUID createdBy,
                          java.time.Instant createdAt, java.time.Instant closedAt, UUID closedBy, long version) {
        Transfer withLines(List<TransferLine> lines) {
            return new Transfer(id, number, from, to, lines, status, note, createdBy, createdAt, closedAt, closedBy, version);
        }
    }
}
