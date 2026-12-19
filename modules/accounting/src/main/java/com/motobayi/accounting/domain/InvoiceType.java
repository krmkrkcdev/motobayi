package com.motobayi.accounting.domain;

/**
 * Fatura türü, faturanın sahibine (kaydı tutan organizasyon) göre okunur.
 * <ul>
 *   <li>Satış ve alış iadesi <b>alacak doğurur</b>: karşı taraf bize borçlanır (cari borç).</li>
 *   <li>Alış ve satış iadesi <b>borç doğurur</b>: biz karşı tarafa borçlanırız (cari alacak).</li>
 * </ul>
 * Organizasyonlar arası faturanın karşı taraftaki aynası ters türdür: satış ↔ alış, satış iadesi ↔ alış iadesi.
 */
public enum InvoiceType {
    SALES("SF"), PURCHASE("AF"), SALES_RETURN("SIF"), PURCHASE_RETURN("AIF");

    private final String prefix;

    InvoiceType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }

    public boolean isReturn() {
        return this == SALES_RETURN || this == PURCHASE_RETURN;
    }

    /** Karşı taraf bize borçlanır mı (cari hareketi borç tarafına mı yazılır)? */
    public boolean receivable() {
        return this == SALES || this == PURCHASE_RETURN;
    }

    public InvoiceType mirror() {
        return switch (this) {
            case SALES -> PURCHASE;
            case PURCHASE -> SALES;
            case SALES_RETURN -> PURCHASE_RETURN;
            case PURCHASE_RETURN -> SALES_RETURN;
        };
    }

    /** Bu faturanın iadesi hangi türde kesilir? */
    public InvoiceType returnType() {
        return switch (this) {
            case SALES -> SALES_RETURN;
            case PURCHASE -> PURCHASE_RETURN;
            default -> throw new IllegalStateException("İade faturasının iadesi olmaz");
        };
    }
}
