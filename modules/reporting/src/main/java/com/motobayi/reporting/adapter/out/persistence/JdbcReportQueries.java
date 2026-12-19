package com.motobayi.reporting.adapter.out.persistence;

import com.motobayi.reporting.application.ReportScope;
import com.motobayi.reporting.application.port.ReportQueries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Rapor sorguları: düz SQL. Rapor, iş modüllerinin tablolarını okur ama Java kodlarına bağımlı değildir
 * (bkz. ADR-0015). Kapsam filtresi her sorgunun WHERE'ine {@link #own} ile eklenir; parametre her zaman bağlanır,
 * kullanıcı girdisi SQL'e yazılmaz.
 */
@Repository
class JdbcReportQueries implements ReportQueries {

    private static final Logger log = LoggerFactory.getLogger(JdbcReportQueries.class);

    /** Okuma modelleri, yenileme sırasıyla. */
    static final List<String> VIEWS = List.of("rpt_warranty_monthly", "rpt_turnover_monthly", "rpt_service_monthly");

    /** Birden çok uygulama örneği aynı anda yenilemesin: veritabanı düzeyinde kilit anahtarı. */
    private static final long REFRESH_LOCK = 7_000_001L;

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;

    JdbcReportQueries(NamedParameterJdbcTemplate jdbc, TransactionTemplate tx) {
        this.jdbc = jdbc;
        this.tx = tx;
    }

    /**
     * Bayi kendi satırlarını ({@code dealerColumn}), distribütör kendisiyle ilgili satırları ({@code distributorColumn}),
     * platform her şeyi görür.
     */
    private static String own(ReportScope s, String dealerColumn, String distributorColumn) {
        if (s.platform()) return "true";
        return (s.distributor() ? distributorColumn : dealerColumn) + " = :org";
    }

    private static MapSqlParameterSource params(ReportScope s) {
        return new MapSqlParameterSource("org", s.organizationId()).addValue("linked", s.linkedOrganizationIds().isEmpty()
                ? List.of(new UUID(0, 0)) : List.copyOf(s.linkedOrganizationIds()));
    }

    // ------------------------------------------------------------------ açık iş emirleri

    @Override
    public List<StatusCount> openWorkOrdersByStatus(ReportScope s) {
        return jdbc.query("""
                select status, count(*) as n,
                       avg(extract(epoch from now() - created_at) / 86400.0) as avg_age,
                       max(extract(epoch from now() - created_at) / 86400.0) as max_age
                from work_order
                where status not in ('COMPLETED', 'DELIVERED', 'CANCELLED') and %s
                group by status
                """.formatted(own(s, "dealer_id", "distributor_id")), params(s),
                (rs, i) -> new StatusCount(rs.getString("status"), rs.getLong("n"), rs.getDouble("avg_age"), rs.getDouble("max_age")));
    }

    @Override
    public List<OrganizationCount> openWorkOrdersByDealer(ReportScope s) {
        return jdbc.query("""
                select w.dealer_id, o.name, count(*) as n
                from work_order w join organization o on o.id = w.dealer_id
                where w.status not in ('COMPLETED', 'DELIVERED', 'CANCELLED') and %s
                group by w.dealer_id, o.name
                order by n desc, o.name
                """.formatted(own(s, "w.dealer_id", "w.distributor_id")), params(s),
                (rs, i) -> new OrganizationCount(rs.getObject("dealer_id", UUID.class), rs.getString("name"), rs.getLong("n")));
    }

    @Override
    public List<AgedWorkOrder> oldestOpenWorkOrders(ReportScope s, int limit) {
        return jdbc.query("""
                select w.id, w.number, o.name, w.status, w.created_at,
                       extract(epoch from now() - w.created_at) / 86400.0 as age
                from work_order w join organization o on o.id = w.dealer_id
                where w.status not in ('COMPLETED', 'DELIVERED', 'CANCELLED') and %s
                order by w.created_at
                limit :limit
                """.formatted(own(s, "w.dealer_id", "w.distributor_id")), params(s).addValue("limit", limit),
                (rs, i) -> new AgedWorkOrder(rs.getObject("id", UUID.class), rs.getString("number"), rs.getString("name"),
                        rs.getString("status"), instant(rs, "created_at"), rs.getDouble("age")));
    }

    // ------------------------------------------------------------------ garanti

    @Override
    public List<WarrantyMonth> warrantyByMonth(ReportScope s, LocalDate from) {
        return jdbc.query("""
                select month, sum(claims) as claims, sum(approved) as approved, sum(partially_approved) as partial,
                       sum(rejected) as rejected, sum(claimed_net) as claimed, sum(approved_net) as approved_net,
                       sum(avg_decision_days * claims) / nullif(sum(claims), 0) as decision_days
                from rpt_warranty_monthly
                where month >= :from and %s
                group by month order by month
                """.formatted(own(s, "dealer_id", "distributor_id")), params(s).addValue("from", from),
                (rs, i) -> new WarrantyMonth(date(rs, "month"), rs.getLong("claims"), rs.getLong("approved"), rs.getLong("partial"),
                        rs.getLong("rejected"), rs.getBigDecimal("claimed"), rs.getBigDecimal("approved_net"),
                        nullableDouble(rs, "decision_days")));
    }

    @Override
    public List<WarrantyByDealer> warrantyByDealer(ReportScope s, LocalDate from) {
        return jdbc.query("""
                select r.dealer_id, o.name, sum(r.claims) as claims, sum(r.rejected) as rejected,
                       sum(r.claimed_net) as claimed, sum(r.approved_net) as approved_net
                from rpt_warranty_monthly r join organization o on o.id = r.dealer_id
                where r.month >= :from and %s
                group by r.dealer_id, o.name
                order by claimed desc
                """.formatted(own(s, "r.dealer_id", "r.distributor_id")), params(s).addValue("from", from),
                (rs, i) -> new WarrantyByDealer(rs.getObject("dealer_id", UUID.class), rs.getString("name"), rs.getLong("claims"),
                        rs.getLong("rejected"), rs.getBigDecimal("claimed"), rs.getBigDecimal("approved_net")));
    }

    @Override
    public PendingClaims pendingClaims(ReportScope s) {
        return jdbc.queryForObject("""
                select count(*) filter (where status = 'SUBMITTED') as submitted,
                       count(*) filter (where status = 'INFO_REQUESTED') as info,
                       coalesce(avg(extract(epoch from now() - submitted_at) / 86400.0), 0) as waiting
                from warranty_claim
                where status in ('SUBMITTED', 'INFO_REQUESTED') and %s
                """.formatted(own(s, "dealer_id", "distributor_id")), params(s),
                (rs, i) -> new PendingClaims(rs.getLong("submitted"), rs.getLong("info"), rs.getDouble("waiting")));
    }

    // ------------------------------------------------------------------ stok

    /**
     * Depo kapsamı: bayi kendi depoları; distribütör kendi depoları ve bağlı bayilerin depolarındaki kendi markasının
     * parçaları (gereksinim: distribütör bağlı bayilerin kendi markasına ait stoğunu görür); platform hepsi.
     */
    private static String warehouseScope(ReportScope s) {
        if (s.platform()) return "true";
        if (s.distributor()) return "(w.organization_id = :org or (w.organization_id in (:linked) and p.distributor_id = :org))";
        return "w.organization_id = :org";
    }

    @Override
    public List<WarehouseValue> stockByWarehouse(ReportScope s) {
        return jdbc.query("""
                select w.id, o.name as org, w.code, w.name, count(distinct l.part_id) as parts,
                       sum(l.remaining) as qty, sum(l.remaining * l.unit_cost) as value
                from stock_lot l
                join warehouse w on w.id = l.warehouse_id
                join organization o on o.id = w.organization_id
                join part p on p.id = l.part_id
                where l.remaining > 0 and %s
                group by w.id, o.name, w.code, w.name
                order by value desc
                """.formatted(warehouseScope(s)), params(s),
                (rs, i) -> new WarehouseValue(rs.getObject("id", UUID.class), rs.getString("org"), rs.getString("code"),
                        rs.getString("name"), rs.getLong("parts"), rs.getBigDecimal("qty"), money(rs, "value")));
    }

    @Override
    public List<GroupValue> stockByGroup(ReportScope s, int limit) {
        return jdbc.query("""
                select coalesce(g.name, 'Grupsuz') as grp, sum(l.remaining) as qty, sum(l.remaining * l.unit_cost) as value
                from stock_lot l
                join warehouse w on w.id = l.warehouse_id
                join part p on p.id = l.part_id
                left join part_group g on g.id = p.part_group_id
                where l.remaining > 0 and %s
                group by 1
                order by value desc
                limit :limit
                """.formatted(warehouseScope(s)), params(s).addValue("limit", limit),
                (rs, i) -> new GroupValue(rs.getString("grp"), rs.getBigDecimal("qty"), money(rs, "value")));
    }

    @Override
    public List<CriticalItem> criticalStock(ReportScope s) {
        return jdbc.query("""
                select m.dealer_id, o.name as dealer, p.code, p.name, m.quantity as minimum,
                       coalesce(sum(i.on_hand - i.reserved), 0) as available
                from minimum_stock m
                join organization o on o.id = m.dealer_id
                join part p on p.id = m.part_id
                left join warehouse w on w.organization_id = m.dealer_id and w.active
                left join stock_item i on i.warehouse_id = w.id and i.part_id = m.part_id
                where %s
                group by m.dealer_id, o.name, p.code, p.name, m.quantity
                having coalesce(sum(i.on_hand - i.reserved), 0) < m.quantity
                order by coalesce(sum(i.on_hand - i.reserved), 0)::numeric / m.quantity, o.name, p.code
                """.formatted(own(s, "m.dealer_id", "m.distributor_id")), params(s),
                (rs, i) -> new CriticalItem(rs.getObject("dealer_id", UUID.class), rs.getString("dealer"), rs.getString("code"),
                        rs.getString("name"), rs.getBigDecimal("available"), rs.getBigDecimal("minimum")));
    }

    // ------------------------------------------------------------------ ciro

    @Override
    public List<TurnoverMonth> turnoverByMonth(ReportScope s, LocalDate from) {
        return jdbc.query("""
                select month, sum(net) as net, sum(invoices) as invoices
                from rpt_turnover_monthly
                where month >= :from and %s
                group by month order by month
                """.formatted(s.platform() ? "true" : "owner_id = :org"), params(s).addValue("from", from),
                (rs, i) -> new TurnoverMonth(date(rs, "month"), rs.getBigDecimal("net"), rs.getLong("invoices")));
    }

    @Override
    public List<TurnoverParty> turnoverTop(ReportScope s, LocalDate from, int limit) {
        String sql = s.platform() ? """
                select r.owner_id as id, o.name, o.type as kind, sum(r.net) as net, sum(r.invoices) as invoices
                from rpt_turnover_monthly r join organization o on o.id = r.owner_id
                where r.month >= :from
                group by r.owner_id, o.name, o.type
                order by net desc limit :limit
                """ : """
                select r.account_id as id, max(r.counterparty_name) as name, r.counterparty_kind as kind,
                       sum(r.net) as net, sum(r.invoices) as invoices
                from rpt_turnover_monthly r
                where r.month >= :from and r.owner_id = :org
                group by r.account_id, r.counterparty_kind
                order by net desc limit :limit
                """;
        return jdbc.query(sql, params(s).addValue("from", from).addValue("limit", limit),
                (rs, i) -> new TurnoverParty(rs.getObject("id", UUID.class), rs.getString("name"), rs.getString("kind"),
                        rs.getBigDecimal("net"), rs.getLong("invoices")));
    }

    // ------------------------------------------------------------------ servis verimliliği

    @Override
    public List<ServiceMonth> serviceByMonth(ReportScope s, LocalDate from) {
        return jdbc.query("""
                select month, sum(work_orders) as n, sum(avg_lead_hours * work_orders) / nullif(sum(work_orders), 0) as lead,
                       sum(labor_hours) as hours, sum(labor_net) as labor, sum(part_net) as part
                from rpt_service_monthly
                where month >= :from and %s
                group by month order by month
                """.formatted(own(s, "dealer_id", "distributor_id")), params(s).addValue("from", from),
                (rs, i) -> new ServiceMonth(date(rs, "month"), rs.getLong("n"), rs.getDouble("lead"), rs.getBigDecimal("hours"),
                        rs.getBigDecimal("labor"), rs.getBigDecimal("part")));
    }

    @Override
    public List<ServiceByDealer> serviceByDealer(ReportScope s, LocalDate from) {
        return jdbc.query("""
                select r.dealer_id, o.name, sum(r.work_orders) as n,
                       sum(r.avg_lead_hours * r.work_orders) / nullif(sum(r.work_orders), 0) as lead,
                       sum(r.labor_hours) as hours, sum(r.labor_net) as labor, sum(r.part_net) as part,
                       sum(r.warranty_net) as warranty
                from rpt_service_monthly r join organization o on o.id = r.dealer_id
                where r.month >= :from and %s
                group by r.dealer_id, o.name
                order by n desc
                """.formatted(own(s, "r.dealer_id", "r.distributor_id")), params(s).addValue("from", from),
                (rs, i) -> new ServiceByDealer(rs.getObject("dealer_id", UUID.class), rs.getString("name"), rs.getLong("n"),
                        rs.getDouble("lead"), rs.getBigDecimal("hours"), rs.getBigDecimal("labor"), rs.getBigDecimal("part"),
                        rs.getBigDecimal("warranty")));
    }

    // ------------------------------------------------------------------ yenileme

    @Override
    public Instant refreshedAt() {
        return jdbc.query("select min(refreshed_at) from report_refresh", (rs, i) -> instant(rs, 1)).stream()
                .findFirst().orElse(null);
    }

    /**
     * {@code concurrently}: yenileme sürerken okuyanlar eski veriyi görmeye devam eder (tekil indeks gerekir).
     * {@code pg_try_advisory_xact_lock}: başka bir örnek o anda yeniliyorsa beklemeden çıkılır; kilit transaction
     * bitince kendiliğinden bırakılır.
     */
    @Override
    public boolean refresh() {
        Boolean done = tx.execute(status -> {
            Boolean locked = jdbc.getJdbcTemplate().queryForObject("select pg_try_advisory_xact_lock(?)", Boolean.class, REFRESH_LOCK);
            if (!Boolean.TRUE.equals(locked)) return false;
            for (String view : VIEWS) {
                long start = System.nanoTime();
                jdbc.getJdbcTemplate().execute("refresh materialized view concurrently " + view);
                long ms = (System.nanoTime() - start) / 1_000_000;
                jdbc.update("""
                        insert into report_refresh (view_name, refreshed_at, duration_ms) values (:v, now(), :ms)
                        on conflict (view_name) do update set refreshed_at = excluded.refreshed_at, duration_ms = excluded.duration_ms
                        """, new MapSqlParameterSource("v", view).addValue("ms", ms));
                log.debug("Rapor görünümü yenilendi: {} ({} ms)", view, ms);
            }
            return true;
        });
        return Boolean.TRUE.equals(done);
    }

    // ------------------------------------------------------------------ yardımcılar

    private static Instant instant(ResultSet rs, Object column) throws SQLException {
        Timestamp t = column instanceof Integer i ? rs.getTimestamp(i) : rs.getTimestamp((String) column);
        return t == null ? null : t.toInstant();
    }

    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        BigDecimal v = rs.getBigDecimal(column);
        return v == null ? null : v.doubleValue();
    }

    private static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    private static BigDecimal money(ResultSet rs, String column) throws SQLException {
        BigDecimal v = rs.getBigDecimal(column);
        return v == null ? BigDecimal.ZERO : v.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
