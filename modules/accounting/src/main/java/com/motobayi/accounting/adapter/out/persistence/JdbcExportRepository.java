package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.accounting.application.port.ExportRepository;
import com.motobayi.accounting.domain.ExportStatus;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.motobayi.accounting.adapter.out.persistence.Sql.*;

@Repository
class JdbcExportRepository implements ExportRepository {

    private final JdbcClient jdbc;

    JdbcExportRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Export> find(UUID invoiceId) {
        return jdbc.sql("select *, payload::text as payload_text from accounting_export where invoice_id = :id")
                .param("id", invoiceId).query((rs, n) -> map(rs)).optional();
    }

    @Override
    public Export start(UUID invoiceId, UUID ownerId, String invoiceNumber, String payload, Instant now) {
        // Aynı anda iki başlatma (olay + kullanıcının "yeniden dene"si) tek satırda buluşur; çakışma hata değil.
        jdbc.sql("""
                        insert into accounting_export (invoice_id, owner_id, invoice_number, status, attempts, payload, created_at, updated_at)
                        values (:id, :owner, :number, 'PENDING', 1, cast(:payload as jsonb), :now, :now)
                        on conflict (invoice_id) do update
                            set status = 'PENDING', attempts = accounting_export.attempts + 1, updated_at = :now
                            where accounting_export.status <> 'EXPORTED'""")
                .param("id", invoiceId).param("owner", ownerId).param("number", invoiceNumber).param("payload", payload)
                .param("now", ts(now)).update();
        return find(invoiceId).orElseThrow();
    }

    @Override
    public void markExported(UUID invoiceId, String externalRef, Instant now) {
        jdbc.sql("""
                        update accounting_export set status = 'EXPORTED', external_ref = :ref, last_error = null,
                               exported_at = :now, updated_at = :now
                        where invoice_id = :id""")
                .param("id", invoiceId).param("ref", externalRef).param("now", ts(now)).update();
    }

    @Override
    public void markFailed(UUID invoiceId, String error, Instant now) {
        // Bu arada başka bir deneme başarılı olduysa onu ezme.
        jdbc.sql("""
                        update accounting_export set status = 'FAILED', last_error = :error, updated_at = :now
                        where invoice_id = :id and status <> 'EXPORTED'""")
                .param("id", invoiceId).param("error", error == null ? null : error.substring(0, Math.min(500, error.length())))
                .param("now", ts(now)).update();
    }

    @Override
    public PageResult<Summary> search(UUID ownerIdOrNull, ExportStatus statusOrNull, String text, PageQuery page) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (ownerIdOrNull != null) {
            where.append(" and e.owner_id = :owner");
            params.put("owner", ownerIdOrNull);
        }
        if (statusOrNull != null) {
            where.append(" and e.status = :status");
            params.put("status", statusOrNull.name());
        }
        if (text != null && !text.isBlank()) {
            where.append(" and (lower(e.invoice_number) like :text or lower(i.counterparty_name) like :text)");
            params.put("text", like(text));
        }
        String from = " from accounting_export e join invoice i on i.id = e.invoice_id";
        long total = jdbc.sql("select count(*)" + from + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<Summary> rows = jdbc.sql("select e.*, e.payload::text as payload_text, i.type as invoice_type, i.counterparty_name, i.gross_total"
                        + from + where + " order by e.updated_at desc limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> new Summary(map(rs), rs.getString("invoice_type"), rs.getString("counterparty_name"),
                        money(rs, "gross_total")))
                .list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }

    @Override
    public Map<ExportStatus, Long> counts(UUID ownerIdOrNull) {
        Map<ExportStatus, Long> counts = new EnumMap<>(ExportStatus.class);
        for (ExportStatus s : ExportStatus.values()) {
            counts.put(s, 0L);
        }
        jdbc.sql("select status, count(*) as n from accounting_export where (cast(:owner as uuid) is null or owner_id = :owner) group by status")
                .param("owner", ownerIdOrNull)
                .query((rs, n) -> counts.put(ExportStatus.valueOf(rs.getString("status")), rs.getLong("n")))
                .list();
        return counts;
    }

    private static Export map(ResultSet rs) throws SQLException {
        return new Export(uuid(rs, "invoice_id"), uuid(rs, "owner_id"), rs.getString("invoice_number"),
                ExportStatus.valueOf(rs.getString("status")), rs.getInt("attempts"), rs.getString("last_error"),
                rs.getString("external_ref"), rs.getString("payload_text"), instant(rs, "created_at"), instant(rs, "updated_at"),
                instant(rs, "exported_at"));
    }
}
