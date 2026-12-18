package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Şasi numarası (VIN, ISO 3779): 17 karakter, harf ve rakam. I, O ve Q kullanılmaz (1 ve 0 ile karışmasın diye).
 * Boşluklar atılır, büyük harfe çevrilir.
 */
public final class Vin {

    private static final Pattern FORMAT = Pattern.compile("^[A-HJ-NPR-Z0-9]{17}$");

    public static String normalize(String raw) {
        String vin = raw == null ? "" : raw.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (!FORMAT.matcher(vin).matches()) {
            throw new DomainException("vehicle.invalid-vin", "Şasi numarası 17 karakter olmalı; I, O ve Q harfleri kullanılamaz");
        }
        return vin;
    }

    private Vin() {
    }
}
