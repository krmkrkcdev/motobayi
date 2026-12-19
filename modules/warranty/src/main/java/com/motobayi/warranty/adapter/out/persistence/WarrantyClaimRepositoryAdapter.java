package com.motobayi.warranty.adapter.out.persistence;

import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import com.motobayi.warranty.application.port.WarrantyClaimRepository;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.WarrantyClaim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

interface WarrantyClaimJpa extends JpaRepository<WarrantyClaimEntity, UUID> {

    boolean existsByWorkOrderId(UUID workOrderId);
}

@Repository
class WarrantyClaimRepositoryAdapter implements WarrantyClaimRepository {

    private final WarrantyClaimJpa jpa;
    private final JdbcClient jdbc;
    private final Clock clock;

    WarrantyClaimRepositoryAdapter(WarrantyClaimJpa jpa, JdbcClient jdbc, Clock clock) {
        this.jpa = jpa;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public long nextNumber() {
        return jdbc.sql("select nextval('warranty_claim_number_seq')").query(Long.class).single();
    }

    @Override
    public Optional<WarrantyClaim> findById(UUID id) {
        return jpa.findById(id).map(WarrantyClaimEntity::toDomain);
    }

    @Override
    public boolean existsForWorkOrder(UUID workOrderId) {
        return jpa.existsByWorkOrderId(workOrderId);
    }

    @Override
    public WarrantyClaim save(WarrantyClaim c) {
        WarrantyClaimEntity entity = jpa.findById(c.id()).orElse(null);
        if (entity == null) {
            return jpa.saveAndFlush(WarrantyClaimEntity.newFrom(c, clock.instant())).toDomain();
        }
        if (entity.version() != c.version()) {
            throw new ConcurrencyConflictException("Garanti başvurusu", c.number());
        }
        entity.apply(c, clock.instant());
        return jpa.saveAndFlush(entity).toDomain();
    }

    @Override
    public PageResult<Summary> search(Query q, PageQuery page) {
        if (q.dealerIdsOrNull() != null && q.dealerIdsOrNull().isEmpty()) {
            return new PageResult<>(List.of(), page.page(), page.size(), 0);
        }
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (q.dealerIdsOrNull() != null) {
            where.append(" and c.dealer_id in (:dealers)");
            params.put("dealers", q.dealerIdsOrNull());
        }
        if (q.distributorIdOrNull() != null) {
            where.append(" and c.distributor_id = :distributor");
            params.put("distributor", q.distributorIdOrNull());
        }
        if (q.statuses() != null && !q.statuses().isEmpty()) {
            where.append(" and c.status in (:statuses)");
            params.put("statuses", q.statuses().stream().map(Enum::name).toList());
        }
        if (q.workOrderIdOrNull() != null) {
            where.append(" and c.work_order_id = :workOrder");
            params.put("workOrder", q.workOrderIdOrNull());
        }
        if (q.text() != null && !q.text().isBlank()) {
            where.append(" and (c.number like :text or c.work_order_number like :text or c.vin like :text)");
            params.put("text", "%" + q.text().replaceAll("\\s", "").toUpperCase(Locale.ROOT).replace("%", "").replace("_", "") + "%");
        }
        long total = jdbc.sql("select count(*) from warranty_claim c" + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        // Tutarlar satır satır, domain'deki gibi kuruşa yuvarlanarak toplanır (net + KDV).
        List<Summary> rows = jdbc.sql("""
                        select c.id, c.number, c.status, c.dealer_id, c.work_order_id, c.work_order_number, c.vin, c.model_id,
                               c.submit_deadline, c.submitted_at, c.created_at, t.line_count, t.claimed, t.approved
                        from warranty_claim c
                        join lateral (
                            select count(*) as line_count,
                                   sum(round(l.quantity * l.unit_price, 2) + round(round(l.quantity * l.unit_price, 2) * l.vat_rate / 100, 2)) as claimed,
                                   sum(l.approved_net + round(l.approved_net * l.vat_rate / 100, 2)) as approved
                            from warranty_claim_line l where l.claim_id = c.id) t on true
                        """ + where + " order by c.created_at desc, c.number desc limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> {
                    ClaimStatus status = ClaimStatus.valueOf(rs.getString("status"));
                    BigDecimal approved = rs.getBigDecimal("approved");
                    Timestamp submitted = rs.getTimestamp("submitted_at");
                    return new Summary(rs.getObject("id", UUID.class), rs.getString("number"), status,
                            rs.getObject("dealer_id", UUID.class), null, rs.getObject("work_order_id", UUID.class),
                            rs.getString("work_order_number"), rs.getString("vin"), rs.getObject("model_id", UUID.class),
                            rs.getInt("line_count"), Money.of(rs.getBigDecimal("claimed"), Money.TRY),
                            status.decided() && approved != null ? Money.of(approved, Money.TRY) : null,
                            rs.getDate("submit_deadline").toLocalDate(), submitted == null ? null : submitted.toInstant(),
                            rs.getTimestamp("created_at").toInstant());
                })
                .list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }
}
