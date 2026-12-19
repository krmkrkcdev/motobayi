package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.LedgerEntry;
import com.motobayi.shared.domain.Money;

import java.util.List;
import java.util.UUID;

public interface LedgerRepository {

    void append(LedgerEntry entry);

    /** Carinin ekstresi: tarih sırasıyla hareketler ve her satırdaki yürüyen bakiye. */
    List<StatementLine> statement(UUID accountId);

    record StatementLine(LedgerEntry entry, Money balance) {
    }
}
