package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Araç. Şasi numarasıyla tekildir ve tüm platformda tek kayıttır: aynı motosiklet farklı bayilere gidebilir.
 * Modeli üzerinden bir distribütöre (markanın sahibine) bağlıdır.
 *
 * @param warrantyStart garantinin başladığı gün (satış tarihi)
 * @param lastKm        en son iş emrinde okunan km; km geriye gidemez
 */
public record Vehicle(UUID id, String vin, UUID modelId, UUID distributorId, String plate, LocalDate warrantyStart,
                      int lastKm, UUID registeredBy, long version) {

    private static final Pattern PLATE = Pattern.compile("^(0[1-9]|[1-7][0-9]|8[01])[A-Z]{1,3}[0-9]{2,4}$");

    public Vehicle {
        Objects.requireNonNull(id);
        Objects.requireNonNull(modelId);
        Objects.requireNonNull(distributorId);
    }

    public static Vehicle register(String vin, UUID modelId, UUID distributorId, String plate, LocalDate warrantyStart,
                                   int km, UUID dealerId, LocalDate today) {
        if (warrantyStart == null || warrantyStart.isAfter(today)) {
            throw new DomainException("vehicle.invalid-warranty-start", "Satış (garanti başlangıç) tarihi bugünden sonra olamaz");
        }
        requireValidKm(km);
        return new Vehicle(UUID.randomUUID(), Vin.normalize(vin), modelId, distributorId, normalizePlate(plate),
                warrantyStart, km, dealerId, 0);
    }

    /** Yeni okunan km. Gösterge değişimi gibi istisnalar bu aşamanın kapsamı dışında: km geriye gidemez. */
    public Vehicle recordKm(int km) {
        requireValidKm(km);
        if (km < lastKm) {
            throw new DomainException("vehicle.km-decreased",
                    "Km son kayıttan (%,d) küçük olamaz".formatted(lastKm));
        }
        return new Vehicle(id, vin, modelId, distributorId, plate, warrantyStart, km, registeredBy, version);
    }

    public Vehicle withPlate(String newPlate) {
        return new Vehicle(id, vin, modelId, distributorId, normalizePlate(newPlate), warrantyStart, lastKm, registeredBy, version);
    }

    /** Türk plakası: il kodu (01-81) + 1-3 harf + 2-4 rakam. Boş bırakılabilir (yeni araç henüz plakasız olabilir). */
    static String normalizePlate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String plate = raw.replaceAll("\\s", "").toUpperCase(Locale.forLanguageTag("tr-TR"));
        if (!PLATE.matcher(plate).matches()) {
            throw new DomainException("vehicle.invalid-plate", "Plaka biçimi geçersiz (ör. 34 ABC 123)");
        }
        return plate;
    }

    private static void requireValidKm(int km) {
        if (km < 0 || km > 2_000_000) {
            throw new DomainException("vehicle.invalid-km", "Km 0 ile 2.000.000 arasında olmalı");
        }
    }
}
