package com.motobayi.accounting.domain;

/** Tahsilat: para bize girer, karşı tarafın borcu düşer. Ödeme: para bizden çıkar, bizim borcumuz düşer. */
public enum PaymentDirection {
    RECEIPT("TH"), DISBURSEMENT("OD");

    private final String prefix;

    PaymentDirection(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }

    /** Tahsilat satış faturalarını, ödeme alış faturalarını kapatır. */
    public InvoiceType closes() {
        return this == RECEIPT ? InvoiceType.SALES : InvoiceType.PURCHASE;
    }
}
