package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.accounting.application.port.PaymentRepository;
import com.motobayi.accounting.domain.Payment;
import com.motobayi.accounting.domain.PaymentDirection;
import com.motobayi.accounting.domain.PaymentMethod;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.motobayi.accounting.adapter.out.persistence.Sql.*;

@Repository
class JdbcPaymentRepository implements PaymentRepository {

    private final JdbcClient jdbc;

    JdbcPaymentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Payment insert(Payment p) {
        jdbc.sql("""
                        insert into payment (id, owner_id, direction, number, account_id, date, amount, method, note, created_by, created_at)
                        values (:id, :owner, :direction, :number, :account, :date, :amount, :method, :note, :createdBy, :createdAt)""")
                .param("id", p.id()).param("owner", p.ownerId()).param("direction", p.direction().name()).param("number", p.number())
                .param("account", p.accountId()).param("date", p.date()).param("amount", p.amount().amount())
                .param("method", p.method().name()).param("note", p.note()).param("createdBy", p.createdBy())
                .param("createdAt", ts(p.createdAt())).update();
        for (Payment.Allocation a : p.allocations()) {
            jdbc.sql("insert into payment_allocation (payment_id, invoice_id, invoice_number, amount) values (:p, :i, :n, :a)")
                    .param("p", p.id()).param("i", a.invoiceId()).param("n", a.invoiceNumber()).param("a", a.amount().amount()).update();
        }
        return findById(p.id()).orElseThrow();
    }

    @Override
    public Optional<Payment> findById(UUID id) {
        List<Payment.Allocation> allocations = jdbc.sql("select * from payment_allocation where payment_id = :id order by invoice_number")
                .param("id", id)
                .query((rs, n) -> new Payment.Allocation(uuid(rs, "invoice_id"), rs.getString("invoice_number"), money(rs, "amount")))
                .list();
        return jdbc.sql("select * from payment where id = :id").param("id", id)
                .query((rs, n) -> new Payment(uuid(rs, "id"), uuid(rs, "owner_id"), PaymentDirection.valueOf(rs.getString("direction")),
                        rs.getString("number"), uuid(rs, "account_id"), date(rs, "date"), money(rs, "amount"),
                        PaymentMethod.valueOf(rs.getString("method")), rs.getString("note"), allocations, uuid(rs, "created_by"),
                        instant(rs, "created_at")))
                .optional();
    }

    @Override
    public long nextNumber() {
        return jdbc.sql("select nextval('payment_number_seq')").query(Long.class).single();
    }

    @Override
    public PageResult<Summary> search(UUID ownerIdOrNull, PaymentDirection directionOrNull, UUID accountIdOrNull, String text,
                                      PageQuery page) {
        StringBuilder where = new StringBuilder(" where 1 = 1");
        Map<String, Object> params = new HashMap<>();
        if (ownerIdOrNull != null) {
            where.append(" and p.owner_id = :owner");
            params.put("owner", ownerIdOrNull);
        }
        if (directionOrNull != null) {
            where.append(" and p.direction = :direction");
            params.put("direction", directionOrNull.name());
        }
        if (accountIdOrNull != null) {
            where.append(" and p.account_id = :account");
            params.put("account", accountIdOrNull);
        }
        if (text != null && !text.isBlank()) {
            where.append(" and (lower(p.number) like :text or lower(a.name) like :text)");
            params.put("text", like(text));
        }
        String from = " from payment p join account a on a.id = p.account_id";
        long total = jdbc.sql("select count(*)" + from + where).params(params).query(Long.class).single();
        params.put("limit", page.size());
        params.put("offset", (long) page.page() * page.size());
        List<Summary> rows = jdbc.sql("""
                        select p.*, a.name as account_name,
                               (select coalesce(sum(x.amount), 0) from payment_allocation x where x.payment_id = p.id) as allocated
                        """ + from + where + " order by p.date desc, p.created_at desc limit :limit offset :offset")
                .params(params)
                .query((rs, n) -> new Summary(uuid(rs, "id"), uuid(rs, "owner_id"), PaymentDirection.valueOf(rs.getString("direction")),
                        rs.getString("number"), uuid(rs, "account_id"), rs.getString("account_name"), date(rs, "date"),
                        money(rs, "amount"), money(rs, "allocated"), PaymentMethod.valueOf(rs.getString("method")), rs.getString("note")))
                .list();
        return new PageResult<>(rows, page.page(), page.size(), total);
    }

    @Override
    public List<InvoicePayment> forInvoice(UUID invoiceId) {
        return jdbc.sql("""
                        select p.id, p.number, p.direction, p.date, p.method, x.amount
                        from payment_allocation x join payment p on p.id = x.payment_id
                        where x.invoice_id = :id order by p.date, p.number""")
                .param("id", invoiceId)
                .query((rs, n) -> new InvoicePayment(uuid(rs, "id"), rs.getString("number"),
                        PaymentDirection.valueOf(rs.getString("direction")), date(rs, "date"),
                        PaymentMethod.valueOf(rs.getString("method")), money(rs, "amount")))
                .list();
    }
}
