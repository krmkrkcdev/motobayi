package com.motobayi.inventory.domain;

public enum TransferStatus {
    /** Aynı organizasyonun depoları arası: çıkış ve giriş aynı anda. */
    COMPLETED,
    /** Organizasyonlar arası: gönderen depodan çıktı, alıcı henüz teslim almadı (mal yolda). */
    IN_TRANSIT,
    RECEIVED,
    CANCELLED
}
