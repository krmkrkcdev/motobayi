package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.accounting.application.port.AccountRepository;
import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.motobayi.accounting.adapter.out.persistence.Sql.*;

@Repository
class JdbcAccountRepository implements AccountRepository {

    private static final RowMapper<Account> MAPPER = (rs, n) -> new Account(uuid(rs, "id"), uuid(rs, "owner_id"),
            AccountKind.valueOf(rs.getString("kind")), uuid(rs, "ref_id"), rs.getString("code"), rs.getString("name"),
            rs.getString("tax_number"), rs.getString("phone"), rs.getString("email"), instant(rs, "created_at"), rs.getLong("version"));

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcAccountRepository(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return jdbc.sql("select * from account where id = :id").param("id", id).query(MAPPER).optional();
    }

    @Override
    public Optional<Account> findLinked(UUID ownerId, AccountKind kind, UUID refId) {
        return jdbc.sql("select * from account where owner_id = :owner and kind = :kind and ref_id = :ref")
                .param("owner", ownerId).param("kind", kind.name()).param("ref", refId).query(MAPPER).optional();
    }

    @Override
    public List<Account> organizationAccounts(UUID ownerId) {
        return jdbc.sql("select * from account where owner_id = :owner and kind in ('DEALER', 'DISTRIBUTOR') and ref_id is not null")
                .param("owner", ownerId).query(MAPPER).list();
    }

    @Override
    public Account save(Account a) {
        int updated = jdbc.sql("""
                        update account set name = :name, tax_number = :tax, phone = :phone, email = :email, version = version + 1
                        where id = :id and version = :version""")
                .param("name", a.name()).param("tax", a.taxNumber()).param("phone", a.phone()).param("email", a.email())
                .param("id", a.id()).param("version", a.version()).update();
        if (updated == 0) {
            if (findById(a.id()).isPresent()) {
                throw new ConcurrencyConflictException("Cari hesap", a.code());
            }
            jdbc.sql("""
                            insert into account (id, owner_id, kind, ref_id, code, name, tax_number, phone, email, created_at)
                            values (:id, :owner, :kind, :ref, :code, :name, :tax, :phone, :email, :created)""")
                    .param("id", a.id()).param("owner", a.ownerId()).param("kind", a.kind().name()).param("ref", a.refId())
                    .param("code", a.code()).param("name", a.name()).param("tax", a.taxNumber()).param("phone", a.phone())
                    .param("email", a.email()).param("created", ts(a.createdAt())).update();
        }
        return findById(a.id()).orElseThrow();
    }

    @Override
    public long nextCode() {
        return jdbc.sql("select nextval('account_code_seq')").query(Long.class).single();
    }

    @Override
    public PageResult<Summary> search(UUID ownerIdOrNull, AccountKind kindOrNull, String text, boolean onlyWithBalance, PageQuery page) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (ownerIdOrNull != null) {
            where.append(" and a.owner_id = :owner");
            params.put("owner", ownerIdOrNull);
        }
        if (kindOrNull != null) {
            where.append(" and a.kind = :kind");
            params.put("kind", kindOrNull.name());
        }
        if (text != null && !text.isBlank()) {
            where.append(" and (lower(a.name) like :text or lower(a.code) like :text or a.tax_number like :text)");
            params.put("text", like(text));
        }
        if (onlyWithBalance) {
            where.append(" and coalesce(b.debit, 0) <> coalesce(b.credit, 0)");
        }
        String from = """
                 from account a
                 left join lateral (select sum(debit) as debit, sum(credit) as credit from ledger_entry e where e.account_id = a.id) b on true
                 left join lateral (
                     select sum(case when i.type = 'SALES' then 1 else -1 end * greatest(i.gross_total - i.paid - i.returned, 0)) as overdue
                     from invoice i
                     where i.account_id = a.id and i.status = 'ISSUED' and i.type in ('SALES', 'PURCHASE')
                       and i.issue_date + i.payment_term_days < :today) o on true
                """;
        params.put("today", LocalDate.now(clock));
        long total = jdbc.sql("select count(*)" + from + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<Summary> rows = jdbc.sql("select a.*, b.debit, b.credit, o.overdue" + from + where
                        + " order by lower(a.name), a.code limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> new Summary(uuid(rs, "id"), uuid(rs, "owner_id"), AccountKind.valueOf(rs.getString("kind")),
                        rs.getObject("ref_id") != null, rs.getString("code"), rs.getString("name"), rs.getString("tax_number"), money(rs, "debit"), money(rs, "credit"),
                        money(rs, "debit").minus(money(rs, "credit")), money(rs, "overdue")))
                .list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }
}
