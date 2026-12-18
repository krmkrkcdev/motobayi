package com.motobayi.service.domain;

/**
 * Satırın ödeyeni ("karma ödeme"). Aynı iş emrinde lastik müşteriye, fren balatası garantiye,
 * gecikme jesti olarak işçilik bayiye yazılabilir.
 */
public enum Payer {
    CUSTOMER,
    /** Distribütörden talep edilir (5. aşamada garanti başvurusu bu satırlardan oluşur). */
    WARRANTY,
    /** Bayinin kendi gideri (jest, tekrar iş vb.); müşteriye fatura edilmez. */
    DEALER
}
