package com.motobayi.accounting.domain;

/**
 * Cari hesabın karşı tarafı. Platformda kayıtlı bayi ve distribütörün carisi organizasyona bağlıdır: ilk faturada
 * kendiliğinden ya da listeden seçilerek açılır. Kayıtlı olmayan bayi/distribütör ve tedarikçi elle açılır; müşteri carisi
 * iş emrinin müşterisine bağlı olabilir ya da elle açılır.
 */
public enum AccountKind {
    CUSTOMER, DEALER, DISTRIBUTOR, SUPPLIER;

    /** Bayi ya da distribütör. Cari bir organizasyona bağlıysa faturası karşı tarafta ayna fatura oluşturur. */
    public boolean organization() {
        return this == DEALER || this == DISTRIBUTOR;
    }
}
