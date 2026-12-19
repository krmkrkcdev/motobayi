package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.accounting.application.port.InvoiceRepository;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.accounting.domain.InvoiceLine;
import com.motobayi.accounting.domain.InvoiceStatus;
import com.motobayi.accounting.domain.InvoiceType;
import com.motobayi.accounting.domain.PaymentStatus;
import com.motobayi.accounting.domain.SourceType;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.motobayi.accounting.adapter.out.persistence.Sql.*;

/**
 * Fatura ve satırları. Kayıtta satırlar silinip yeniden yazılır (taslakta satırlar değişebilir, kesilmişte yalnızca
 * iade miktarı değişir); başlıktaki toplamlar her kayıtta domain'den yeniden hesaplanır.
 */
@Repository
class JdbcInvoiceRepository implements InvoiceRepository {

    /** Açık tutar ve kapanma durumu, domain'deki kuralın SQL karşılığı (listelerde faturayı yüklemeden). */
    private static final String SUMMARY_COLUMNS = """
            i.id, i.owner_id, i.type, i.status, i.number, i.account_id, i.counterparty_name, i.source_type, i.source_id,
            i.source_number, i.mirror, i.issue_date, i.issue_date + i.payment_term_days as due_date, i.net_total, i.vat_total,
            i.gross_total, i.created_at,
            case when i.status = 'ISSUED' and i.type in ('SALES', 'PURCHASE') then greatest(i.gross_total - i.paid - i.returned, 0) else 0 end as open,
            case when i.status <> 'ISSUED' or i.type not in ('SALES', 'PURCHASE') then null
                 when i.gross_total - i.paid - i.returned <= 0 then 'PAID'
                 when i.paid = 0 and i.returned = 0 then 'UNPAID'
                 else 'PARTIAL' end as payment_status
            """;

    private static final RowMapper<Summary> SUMMARY = (rs, n) -> new Summary(uuid(rs, "id"), uuid(rs, "owner_id"),
            InvoiceType.valueOf(rs.getString("type")), InvoiceStatus.valueOf(rs.getString("status")), rs.getString("number"),
            uuid(rs, "account_id"), rs.getString("counterparty_name"), SourceType.valueOf(rs.getString("source_type")),
            uuid(rs, "source_id"), rs.getString("source_number"), rs.getBoolean("mirror"), date(rs, "issue_date"),
            date(rs, "due_date"), money(rs, "net_total"), money(rs, "vat_total"), money(rs, "gross_total"), money(rs, "open"),
            rs.getString("payment_status") == null ? null : PaymentStatus.valueOf(rs.getString("payment_status")),
            instant(rs, "created_at"));

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcInvoiceRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<Invoice> findById(UUID id) {
        List<InvoiceLine> lines = jdbc.sql("select * from invoice_line where invoice_id = :id order by position")
                .param("id", id).query(JdbcInvoiceRepository::line).list();
        return jdbc.sql("select * from invoice where id = :id").param("id", id).query((rs, n) -> invoice(rs, lines)).optional();
    }

    @Override
    public Invoice save(Invoice i) {
        Map<String, Object> p = new HashMap<>();
        p.put("id", i.id());
        p.put("owner", i.ownerId());
        p.put("type", i.type().name());
        p.put("status", i.status().name());
        p.put("number", i.number());
        p.put("account", i.counterparty().accountId());
        p.put("cpName", i.counterparty().name());
        p.put("cpTax", i.counterparty().taxNumber());
        p.put("cpOrg", i.counterparty().organizationIdOrNull());
        p.put("sourceType", i.source().type().name());
        p.put("sourceId", i.source().id());
        p.put("sourceNumber", i.source().number());
        p.put("mirror", i.mirror());
        p.put("counterpart", i.counterpartInvoiceId());
        p.put("counterpartNumber", i.counterpartNumber());
        p.put("original", i.originalInvoiceId());
        p.put("originalNumber", i.originalNumber());
        p.put("issueDate", i.issueDate());
        p.put("term", i.paymentTermDays());
        p.put("note", i.note());
        p.put("net", i.net().amount());
        p.put("vat", i.vat().amount());
        p.put("gross", i.gross().amount());
        p.put("paid", i.paid().amount());
        p.put("returned", i.returned().amount());
        p.put("createdBy", i.createdBy());
        p.put("createdAt", ts(i.createdAt()));
        p.put("issuedBy", i.issuedBy());
        p.put("issuedAt", ts(i.issuedAt()));
        p.put("updatedAt", ts(clock.instant()));
        p.put("version", i.version());
        int updated = jdbc.sql("""
                        update invoice set status = :status, number = :number, account_id = :account, counterparty_name = :cpName,
                               counterparty_tax_number = :cpTax, counterparty_org_id = :cpOrg, counterpart_invoice_id = :counterpart,
                               counterpart_number = :counterpartNumber, issue_date = :issueDate, payment_term_days = :term,
                               note = :note, net_total = :net, vat_total = :vat, gross_total = :gross, paid = :paid,
                               returned = :returned, issued_by = :issuedBy, issued_at = :issuedAt, updated_at = :updatedAt,
                               version = version + 1
                        where id = :id and version = :version""").params(p).update();
        if (updated == 0) {
            if (jdbc.sql("select count(*) from invoice where id = :id").param("id", i.id()).query(Long.class).single() > 0) {
                throw new ConcurrencyConflictException("Fatura", i.number() == null ? "taslak" : i.number());
            }
            jdbc.sql("""
                            insert into invoice (id, owner_id, type, status, number, account_id, counterparty_name, counterparty_tax_number,
                                                 counterparty_org_id, source_type, source_id, source_number, mirror, counterpart_invoice_id,
                                                 counterpart_number, original_invoice_id, original_number, issue_date, payment_term_days,
                                                 note, net_total, vat_total, gross_total, paid, returned, created_by, created_at,
                                                 issued_by, issued_at, updated_at)
                            values (:id, :owner, :type, :status, :number, :account, :cpName, :cpTax, :cpOrg, :sourceType, :sourceId,
                                    :sourceNumber, :mirror, :counterpart, :counterpartNumber, :original, :originalNumber, :issueDate,
                                    :term, :note, :net, :vat, :gross, :paid, :returned, :createdBy, :createdAt, :issuedBy,
                                    :issuedAt, :updatedAt)""").params(p).update();
        }
        jdbc.sql("delete from invoice_line where invoice_id = :id").param("id", i.id()).update();
        List<InvoiceLine> lines = i.lines();
        for (int n = 0; n < lines.size(); n++) {
            InvoiceLine l = lines.get(n);
            jdbc.sql("""
                            insert into invoice_line (id, invoice_id, position, code, description, quantity, unit_price, vat_rate,
                                                      source_line_id, returned_quantity)
                            values (:id, :invoice, :position, :code, :description, :quantity, :price, :vat, :source, :returned)""")
                    .param("id", l.id()).param("invoice", i.id()).param("position", n + 1).param("code", l.code())
                    .param("description", l.description()).param("quantity", l.quantity()).param("price", l.unitPrice().amount())
                    .param("vat", l.vatRate()).param("source", l.sourceLineId()).param("returned", l.returnedQuantity()).update();
        }
        return findById(i.id()).orElseThrow();
    }

    @Override
    public void delete(Invoice i) {
        jdbc.sql("delete from invoice_line where invoice_id = :id").param("id", i.id()).update();
        jdbc.sql("delete from invoice where id = :id and version = :version").param("id", i.id()).param("version", i.version()).update();
    }

    @Override
    public boolean existsForSource(UUID ownerId, SourceType type, UUID sourceId) {
        return jdbc.sql("select count(*) from invoice where owner_id = :owner and source_type = :type and source_id = :source and not mirror")
                .param("owner", ownerId).param("type", type.name()).param("source", sourceId).query(Long.class).single() > 0;
    }

    @Override
    public long nextNumber() {
        return jdbc.sql("select nextval('invoice_number_seq')").query(Long.class).single();
    }

    @Override
    public PageResult<Summary> search(Query q, PageQuery page) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (q.ownerIdOrNull() != null) {
            where.append(" and i.owner_id = :owner");
            params.put("owner", q.ownerIdOrNull());
        }
        if (q.types() != null && !q.types().isEmpty()) {
            where.append(" and i.type in (:types)");
            params.put("types", q.types().stream().map(Enum::name).toList());
        }
        if (q.statuses() != null && !q.statuses().isEmpty()) {
            where.append(" and i.status in (:statuses)");
            params.put("statuses", q.statuses().stream().map(Enum::name).toList());
        }
        if (q.paymentStatus() != null) {
            where.append(" and i.status = 'ISSUED' and i.type in ('SALES', 'PURCHASE') and ").append(switch (q.paymentStatus()) {
                case PAID -> "i.gross_total - i.paid - i.returned <= 0";
                case UNPAID -> "i.paid = 0 and i.returned = 0 and i.gross_total > 0";
                case PARTIAL -> "(i.paid > 0 or i.returned > 0) and i.gross_total - i.paid - i.returned > 0";
            });
        }
        if (q.overdueOn() != null) {
            where.append(" and i.status = 'ISSUED' and i.type in ('SALES', 'PURCHASE') and i.gross_total - i.paid - i.returned > 0"
                    + " and i.issue_date + i.payment_term_days < :overdueOn");
            params.put("overdueOn", q.overdueOn());
        }
        if (q.accountIdOrNull() != null) {
            where.append(" and i.account_id = :account");
            params.put("account", q.accountIdOrNull());
        }
        if (q.sourceIdOrNull() != null) {
            where.append(" and i.source_id = :source");
            params.put("source", q.sourceIdOrNull());
        }
        if (q.text() != null && !q.text().isBlank()) {
            where.append(" and (lower(i.number) like :text or lower(i.counterparty_name) like :text or lower(i.source_number) like :text"
                    + " or lower(i.counterpart_number) like :text)");
            params.put("text", like(q.text()));
        }
        long total = jdbc.sql("select count(*) from invoice i" + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        // Taslaklar (tarihsiz) önce, sonra kesim tarihine göre yeniden eskiye.
        List<Summary> rows = jdbc.sql("select " + SUMMARY_COLUMNS + " from invoice i" + where
                        + " order by i.issue_date desc nulls first, i.created_at desc limit :limit offset :offset")
                .params(params).query(SUMMARY).list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }

    @Override
    public List<Summary> open(UUID accountId, InvoiceType type) {
        return jdbc.sql("select " + SUMMARY_COLUMNS + """
                         from invoice i
                        where i.account_id = :account and i.type = :type and i.status = 'ISSUED'
                          and i.gross_total - i.paid - i.returned > 0
                        order by i.issue_date, i.number""")
                .param("account", accountId).param("type", type.name()).query(SUMMARY).list();
    }

    @Override
    public List<Summary> returnsOf(UUID invoiceId) {
        return jdbc.sql("select " + SUMMARY_COLUMNS + " from invoice i where i.original_invoice_id = :id order by i.issue_date, i.number")
                .param("id", invoiceId).query(SUMMARY).list();
    }

    private static InvoiceLine line(ResultSet rs, int n) throws SQLException {
        return new InvoiceLine(uuid(rs, "id"), rs.getString("code"), rs.getString("description"), rs.getBigDecimal("quantity"),
                money(rs, "unit_price"), rs.getBigDecimal("vat_rate"), uuid(rs, "source_line_id"), rs.getBigDecimal("returned_quantity"));
    }

    private static Invoice invoice(ResultSet rs, List<InvoiceLine> lines) throws SQLException {
        return new Invoice(uuid(rs, "id"), uuid(rs, "owner_id"), InvoiceType.valueOf(rs.getString("type")),
                InvoiceStatus.valueOf(rs.getString("status")), rs.getString("number"),
                new Invoice.Counterparty(uuid(rs, "account_id"), rs.getString("counterparty_name"), rs.getString("counterparty_tax_number"),
                        uuid(rs, "counterparty_org_id")),
                new Invoice.Source(SourceType.valueOf(rs.getString("source_type")), uuid(rs, "source_id"), rs.getString("source_number")),
                rs.getBoolean("mirror"), uuid(rs, "counterpart_invoice_id"), rs.getString("counterpart_number"),
                uuid(rs, "original_invoice_id"), rs.getString("original_number"), date(rs, "issue_date"),
                rs.getInt("payment_term_days"), rs.getString("note"), lines, money(rs, "paid"), money(rs, "returned"),
                uuid(rs, "created_by"), instant(rs, "created_at"), uuid(rs, "issued_by"), instant(rs, "issued_at"),
                rs.getLong("version"));
    }
}
