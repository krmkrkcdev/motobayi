package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.domain.Warehouse;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** JDBC satır dönüştürme yardımcıları. */
final class Rows {

    static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }

    static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    static Money tl(BigDecimal amount) {
        return amount == null ? null : Money.of(amount, Money.TRY);
    }

    static Warehouse warehouse(ResultSet rs, String prefix) throws SQLException {
        return new Warehouse(uuid(rs, prefix + "id"), uuid(rs, prefix + "organization_id"), rs.getString(prefix + "code"),
                rs.getString(prefix + "name"), rs.getBoolean(prefix + "central"), rs.getBoolean(prefix + "active"));
    }

    private Rows() {
    }
}
