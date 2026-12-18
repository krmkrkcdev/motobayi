package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Bayinin müşterisi. Kişisel veridir: yalnızca bayinin kendisi görür (distribütör iş emrinde müşteri bilgisini görmez).
 * Her bayinin müşteri listesi ayrıdır; aynı kişi iki bayide iki ayrı kayıttır.
 */
public record Customer(UUID id, UUID dealerId, String fullName, String phone, String email, long version) {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    public Customer {
        Objects.requireNonNull(id);
        Objects.requireNonNull(dealerId);
    }

    public static Customer create(UUID dealerId, String fullName, String phone, String email) {
        return new Customer(UUID.randomUUID(), dealerId, requireName(fullName), normalizePhone(phone), normalizeEmail(email), 0);
    }

    public Customer update(String fullName, String phone, String email) {
        return new Customer(id, dealerId, requireName(fullName), normalizePhone(phone), normalizeEmail(email), version);
    }

    /** Türkiye cep/sabit hat: 0 ile başlayan 11 hane olarak saklanır ("+90 532 ..." da kabul edilir). */
    static String normalizePhone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.startsWith("90") && digits.length() == 12) {
            digits = "0" + digits.substring(2);
        } else if (digits.length() == 10) {
            digits = "0" + digits;
        }
        if (!digits.matches("^0[2-5][0-9]{9}$")) {
            throw new DomainException("customer.invalid-phone", "Telefon 0 ile başlayan 11 hane olmalı (ör. 0532 000 00 00)");
        }
        return digits;
    }

    private static String normalizeEmail(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String email = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) {
            throw new DomainException("customer.invalid-email", "E-posta biçimi geçersiz");
        }
        return email;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw new DomainException("customer.name-required", "Müşteri adı zorunlu");
        }
        return name.trim().replaceAll("\\s+", " ");
    }
}
