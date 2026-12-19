package com.motobayi.accounting.domain;

/** Taslak değiştirilebilir; kesilen fatura değişmez, düzeltmesi iade faturasıyla yapılır. */
public enum InvoiceStatus {
    DRAFT, ISSUED
}
