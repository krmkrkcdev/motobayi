package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.application.port.CustomerRepository;
import com.motobayi.service.application.port.VehicleRepository;
import com.motobayi.service.application.port.WorkOrderRepository;
import com.motobayi.service.domain.Customer;
import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.service.domain.WorkOrderStatus;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

interface VehicleJpa extends JpaRepository<VehicleEntity, UUID> {
    Optional<VehicleEntity> findByVin(String vin);
}

interface CustomerJpa extends JpaRepository<CustomerEntity, UUID> {
    @Query("""
            select c from CustomerEntity c where c.dealerId = :dealerId
            and (:text is null or lower(c.fullName) like :text escape '\\' or c.phone like :digits)""")
    org.springframework.data.domain.Page<CustomerEntity> search(UUID dealerId, String text, String digits,
                                                                org.springframework.data.domain.Pageable pageable);
}

interface WorkOrderJpa extends JpaRepository<WorkOrderEntity, UUID> {
}

@Repository
class VehicleRepositoryAdapter implements VehicleRepository {

    private final VehicleJpa jpa;

    VehicleRepositoryAdapter(VehicleJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Vehicle> findById(UUID id) {
        return jpa.findById(id).map(VehicleEntity::toDomain);
    }

    @Override
    public List<Vehicle> findAllById(Collection<UUID> ids) {
        return jpa.findAllById(ids).stream().map(VehicleEntity::toDomain).toList();
    }

    @Override
    public Optional<Vehicle> findByVin(String vin) {
        return jpa.findByVin(vin).map(VehicleEntity::toDomain);
    }

    @Override
    public Vehicle save(Vehicle v) {
        VehicleEntity entity = jpa.findById(v.id()).orElse(null);
        if (entity == null) {
            return jpa.saveAndFlush(VehicleEntity.newFrom(v)).toDomain();
        }
        if (entity.version() != v.version()) {
            throw new ConcurrencyConflictException("Araç", v.vin());
        }
        entity.apply(v);
        return jpa.saveAndFlush(entity).toDomain();
    }
}

@Repository
class CustomerRepositoryAdapter implements CustomerRepository {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private final CustomerJpa jpa;

    CustomerRepositoryAdapter(CustomerJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<Customer> findById(UUID id) {
        return jpa.findById(id).map(CustomerEntity::toDomain);
    }

    @Override
    public List<Customer> findAllById(Collection<UUID> ids) {
        return jpa.findAllById(ids).stream().map(CustomerEntity::toDomain).toList();
    }

    @Override
    public PageResult<Customer> search(UUID dealerId, String textOrNull, PageQuery page) {
        String text = textOrNull == null || textOrNull.isBlank() ? null
                : "%" + textOrNull.trim().toLowerCase(TURKISH).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        String digits = textOrNull == null ? "" : textOrNull.replaceAll("\\D", "");
        var result = jpa.search(dealerId, text, digits.length() >= 3 ? "%" + digits + "%" : "-",
                PageRequest.of(page.page(), page.size(), Sort.by("fullName")));
        return new PageResult<>(result.getContent().stream().map(CustomerEntity::toDomain).toList(), page.page(), page.size(),
                result.getTotalElements());
    }

    @Override
    public Customer save(Customer c) {
        CustomerEntity entity = jpa.findById(c.id()).orElse(null);
        if (entity == null) {
            return jpa.saveAndFlush(CustomerEntity.newFrom(c)).toDomain();
        }
        if (entity.version() != c.version()) {
            throw new ConcurrencyConflictException("Müşteri", c.fullName());
        }
        entity.apply(c);
        return jpa.saveAndFlush(entity).toDomain();
    }
}

@Repository
class WorkOrderRepositoryAdapter implements WorkOrderRepository {

    private final WorkOrderJpa jpa;
    private final JdbcClient jdbc;
    private final Clock clock;

    WorkOrderRepositoryAdapter(WorkOrderJpa jpa, JdbcClient jdbc, Clock clock) {
        this.jpa = jpa;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public long nextNumber() {
        return jdbc.sql("select nextval('work_order_number_seq')").query(Long.class).single();
    }

    @Override
    public Optional<WorkOrder> findById(UUID id) {
        return jpa.findById(id).map(WorkOrderEntity::toDomain);
    }

    @Override
    public WorkOrder save(WorkOrder w) {
        WorkOrderEntity entity = jpa.findById(w.id()).orElse(null);
        if (entity == null) {
            return jpa.saveAndFlush(WorkOrderEntity.newFrom(w, clock.instant())).toDomain();
        }
        if (entity.version() != w.version()) {
            throw new ConcurrencyConflictException("İş emri", w.number());
        }
        entity.apply(w, clock.instant());
        return jpa.saveAndFlush(entity).toDomain();
    }

    @Override
    public List<HistoryEntry> history(UUID vehicleId) {
        Map<UUID, List<HistoryLine>> lines = new HashMap<>();
        jdbc.sql("""
                        select l.work_order_id, l.type, l.code, l.name, l.quantity, l.payer
                        from work_order_line l join work_order w on w.id = l.work_order_id
                        where w.vehicle_id = :vehicle and w.status in ('COMPLETED', 'DELIVERED')
                        order by l.work_order_id, l.position""")
                .param("vehicle", vehicleId)
                .query((rs, n) -> {
                    lines.computeIfAbsent(rs.getObject("work_order_id", UUID.class), k -> new ArrayList<>())
                            .add(new HistoryLine(WorkOrderLine.Type.valueOf(rs.getString("type")), rs.getString("code"),
                                    rs.getString("name"), rs.getBigDecimal("quantity"), "WARRANTY".equals(rs.getString("payer"))));
                    return null;
                }).list();
        return jdbc.sql("""
                        select id, number, dealer_id, created_at, closed_at, km, complaint from work_order
                        where vehicle_id = :vehicle and status in ('COMPLETED', 'DELIVERED')
                        order by km desc, created_at desc""")
                .param("vehicle", vehicleId)
                .query((rs, n) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    return new HistoryEntry(id, rs.getString("number"), rs.getObject("dealer_id", UUID.class),
                            rs.getTimestamp("created_at").toInstant(),
                            rs.getTimestamp("closed_at") == null ? null : rs.getTimestamp("closed_at").toInstant(),
                            rs.getInt("km"), rs.getString("complaint"), lines.getOrDefault(id, List.of()));
                }).list();
    }

    @Override
    public PageResult<Summary> search(Query q, PageQuery page) {
        if (q.dealerIdsOrNull() != null && q.dealerIdsOrNull().isEmpty()) {
            return new PageResult<>(List.of(), page.page(), page.size(), 0);
        }
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (q.dealerIdsOrNull() != null) {
            where.append(" and w.dealer_id in (:dealers)");
            params.put("dealers", q.dealerIdsOrNull());
        }
        if (q.distributorIdOrNull() != null) {
            where.append(" and w.distributor_id = :distributor");
            params.put("distributor", q.distributorIdOrNull());
        }
        if (q.statuses() != null && !q.statuses().isEmpty()) {
            where.append(" and w.status in (:statuses)");
            params.put("statuses", q.statuses().stream().map(Enum::name).toList());
        }
        if (q.text() != null && !q.text().isBlank()) {
            where.append(" and (w.number like :text or v.vin like :text or v.plate like :text)");
            params.put("text", "%" + q.text().replaceAll("\\s", "").toUpperCase(Locale.ROOT).replace("%", "").replace("_", "") + "%");
        }
        String from = " from work_order w join vehicle v on v.id = w.vehicle_id join customer c on c.id = w.customer_id";
        long total = jdbc.sql("select count(*)" + from + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<Summary> rows = jdbc.sql("""
                        select w.id, w.number, w.status, w.dealer_id, w.vehicle_id, v.vin, v.plate, v.model_id, c.full_name, w.km, w.created_at,
                               coalesce((select sum(round(l.quantity * l.unit_price, 2) + round(round(l.quantity * l.unit_price, 2) * l.vat_rate / 100, 2))
                                         from work_order_line l where l.work_order_id = w.id), 0) as gross
                        """ + from + where + " order by w.created_at desc, w.number desc limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> new Summary(rs.getObject("id", UUID.class), rs.getString("number"),
                        WorkOrderStatus.valueOf(rs.getString("status")), rs.getObject("dealer_id", UUID.class), null,
                        rs.getObject("vehicle_id", UUID.class), rs.getString("vin"), rs.getString("plate"),
                        rs.getObject("model_id", UUID.class), rs.getString("full_name"), rs.getInt("km"),
                        Money.of(rs.getBigDecimal("gross"), Money.TRY), rs.getTimestamp("created_at").toInstant()))
                .list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }
}
