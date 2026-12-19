package com.motobayi.accounting.domain;

import com.motobayi.shared.domain.Money;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Cari hareket: cari hesabın defterindeki bir satır. Yalnızca eklenir; bakiye hareketlerin toplamıdır
 * (borç − alacak; artı bakiye "karşı taraf bize borçlu" demektir).
 *
 * <ul>
 *   <li>Satış, alış iadesi, ödeme → borç</li>
 *   <li>Alış, satış iadesi, tahsilat → alacak</li>
 * </ul>
 */
public record LedgerEntry(UUID id, UUID ownerId, UUID accountId, LocalDate date, Kind kind, UUID refId, String refNumber,
                          String description, Money debit, Money credit, Instant createdAt) {

    public enum Kind {
        INVOICE, PAYMENT
    }

    public static LedgerEntry forInvoice(Invoice i, Instant now) {
        Money zero = Money.zero(Money.TRY);
        boolean debit = i.type().receivable();
        return new LedgerEntry(UUID.randomUUID(), i.ownerId(), i.counterparty().accountId(), i.issueDate(), Kind.INVOICE, i.id(),
                i.number(), describe(i), debit ? i.gross() : zero, debit ? zero : i.gross(), now);
    }

    public static LedgerEntry forPayment(Payment p, Instant now) {
        Money zero = Money.zero(Money.TRY);
        boolean receipt = p.direction() == PaymentDirection.RECEIPT;
        return new LedgerEntry(UUID.randomUUID(), p.ownerId(), p.accountId(), p.date(), Kind.PAYMENT, p.id(), p.number(),
                receipt ? "Tahsilat" : "Ödeme", receipt ? zero : p.amount(), receipt ? p.amount() : zero, now);
    }

    private static String describe(Invoice i) {
        String type = switch (i.type()) {
            case SALES -> "Satış faturası";
            case PURCHASE -> "Alış faturası";
            case SALES_RETURN -> "Satış iade faturası";
            case PURCHASE_RETURN -> "Alış iade faturası";
        };
        return i.source().number() == null ? type : type + " · " + i.source().number();
    }
}
