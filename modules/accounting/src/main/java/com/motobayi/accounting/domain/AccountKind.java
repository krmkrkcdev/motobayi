package com.motobayi.accounting.domain;

/**
 * Cari hesabın karşı tarafı. Bayi ve distribütör cari hesapları platformdaki organizasyona bağlıdır ve kendiliğinden
 * açılır (ilk faturada); müşteri cari hesabı iş emrinin müşterisine bağlı olabilir ya da elle açılır; tedarikçi elle açılır.
 */
public enum AccountKind {
    CUSTOMER, DEALER, DISTRIBUTOR, SUPPLIER;

    /** Platformdaki bir organizasyonu temsil eder: faturası karşı tarafta ayna fatura oluşturur. */
    public boolean organization() {
        return this == DEALER || this == DISTRIBUTOR;
    }
}
