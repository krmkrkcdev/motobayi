package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.regex.Pattern;

/** Katalog kodları için ortak doğrulama (marka, model, grup, parça, operasyon kodları). */
final class Codes {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9][A-Z0-9._-]{0,39}$");

    static String require(String field, String code) {
        String normalized = code == null ? null : code.trim().toUpperCase(java.util.Locale.ROOT);
        if (normalized == null || !CODE.matcher(normalized).matches()) {
            throw new DomainException(field + ".invalid-code",
                    "Kod büyük harf, rakam, nokta, tire ve alt çizgiden oluşmalı (1-40): " + code);
        }
        return normalized;
    }

    static String requireName(String field, String name) {
        if (name == null || name.isBlank()) {
            throw new DomainException(field + ".name-required", "Ad zorunlu");
        }
        return name.trim();
    }

    private Codes() {
    }
}
