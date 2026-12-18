package com.motobayi.inventory.domain;

import com.motobayi.shared.domain.DomainException;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** Depo. Her depo bir organizasyona (bayi ya da distribütör) aittir; distribütörün ana deposu "merkez" depodur. */
public record Warehouse(UUID id, UUID organizationId, String code, String name, boolean central, boolean active) {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{1,29}$");

    public Warehouse {
        Objects.requireNonNull(id);
        Objects.requireNonNull(organizationId);
    }

    public static Warehouse create(UUID organizationId, String code, String name, boolean central) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new DomainException("warehouse.invalid-code", "Depo kodu büyük harf, rakam, - ve _ içermeli (2-30)");
        }
        if (name == null || name.isBlank()) {
            throw new DomainException("warehouse.name-required", "Depo adı zorunlu");
        }
        return new Warehouse(UUID.randomUUID(), organizationId, normalized, name.trim(), central, true);
    }
}
