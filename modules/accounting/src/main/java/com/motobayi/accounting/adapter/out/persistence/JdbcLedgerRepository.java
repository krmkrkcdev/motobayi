package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.accounting.application.port.LedgerRepository;
import com.motobayi.accounting.domain.LedgerEntry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

import static com.motobayi.accounting.adapter.out.persistence.Sql.*;

@Repository
class JdbcLedgerRepository implements LedgerRepository {

    private final JdbcClient jdbc;

    JdbcLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(LedgerEntry e) {
        jdbc.sql("""
                        insert into ledger_entry (id, owner_id, account_id, date, kind, ref_id, ref_number, description, debit, credit, created_at)
                        values (:id, :owner, :account, :date, :kind, :ref, :refNumber, :description, :debit, :credit, :createdAt)""")
                .param("id", e.id()).param("owner", e.ownerId()).param("account", e.accountId()).param("date", e.date())
                .param("kind", e.kind().name()).param("ref", e.refId()).param("refNumber", e.refNumber())
                .param("description", e.description()).param("debit", e.debit().amount()).param("credit", e.credit().amount())
                .param("createdAt", ts(e.createdAt())).update();
    }

    /** Yürüyen bakiye pencere fonksiyonuyla veritabanında hesaplanır: satır sayısı ne olursa olsun tek sorgu. */
    @Override
    public List<StatementLine> statement(UUID accountId) {
        return jdbc.sql("""
                        select e.*, sum(e.debit - e.credit) over (order by e.date, e.created_at, e.id) as balance
                        from ledger_entry e where e.account_id = :account
                        order by e.date, e.created_at, e.id""")
                .param("account", accountId)
                .query((rs, n) -> new StatementLine(new LedgerEntry(uuid(rs, "id"), uuid(rs, "owner_id"), uuid(rs, "account_id"),
                        date(rs, "date"), LedgerEntry.Kind.valueOf(rs.getString("kind")), uuid(rs, "ref_id"), rs.getString("ref_number"),
                        rs.getString("description"), money(rs, "debit"), money(rs, "credit"), instant(rs, "created_at")),
                        money(rs, "balance")))
                .list();
    }
}
