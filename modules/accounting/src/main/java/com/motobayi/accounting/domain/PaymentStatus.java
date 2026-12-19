package com.motobayi.accounting.domain;

/** Kesilmiş faturanın kapanma durumu: açık tutar = toplam − tahsilat/ödeme − iadeler. */
public enum PaymentStatus {
    UNPAID, PARTIAL, PAID
}
