package com.motobayi.shared.domain;

/**
 * Bir iş kuralı ihlal edildiğinde fırlatılır (ör. "rezerve stoktan fazla düşülemez").
 *
 * <p>{@code code} makinenin okuyacağı sabit bir anahtardır (frontend çeviri/eşleme için),
 * mesaj ise insan için. Web katmanı bunu HTTP 422 + RFC 9457 ProblemDetail'e çevirir;
 * domain katmanı HTTP'den habersizdir.
 */
public class DomainException extends RuntimeException {

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
