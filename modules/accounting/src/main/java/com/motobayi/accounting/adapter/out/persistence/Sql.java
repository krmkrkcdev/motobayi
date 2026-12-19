package com.motobayi.accounting.adapter.out.persistence;

import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

/** JDBC eşlemelerinde tekrar eden küçük dönüşümler. */
final class Sql {

    private Sql() {
    }

    static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    static Money money(ResultSet rs, String column) throws SQLException {
        BigDecimal v = rs.getBigDecimal(column);
        return Money.of(v == null ? BigDecimal.ZERO : v, Money.TRY);
    }

    static LocalDate date(ResultSet rs, String column) throws SQLException {
        Date d = rs.getDate(column);
        return d == null ? null : d.toLocalDate();
    }

    static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp t = rs.getTimestamp(column);
        return t == null ? null : t.toInstant();
    }

    static Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    /** Arama metni: büyük/küçük harf duyarsız, LIKE özel karakterleri temizlenmiş. */
    static String like(String text) {
        return "%" + text.trim().toLowerCase(Locale.forLanguageTag("tr")).replace("%", "").replace("_", "") + "%";
    }
}
