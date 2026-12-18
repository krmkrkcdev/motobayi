package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * İşçilik saat ücreti. Distribütör bir varsayılan ücret belirler; isterse belirli bir bayiye özel ücret
 * tanımlar (ör. büyükşehir bayisi daha yüksek). Ücretler geçerlilik tarihiyle tutulur ve silinmez:
 * geçmiş tarihli bir iş emri, o tarihte geçerli olan ücretle hesaplanabilsin.
 */
public record LaborRate(UUID id, UUID distributorId, UUID dealerId, Money hourlyRate, LocalDate validFrom) {

    public LaborRate {
        Objects.requireNonNull(id);
        Objects.requireNonNull(distributorId);
        Objects.requireNonNull(validFrom);
        if (hourlyRate == null || hourlyRate.isNegative() || hourlyRate.isZero()) {
            throw new DomainException("labor-rate.invalid", "Saat ücreti 0'dan büyük olmalı");
        }
    }

    public static LaborRate create(UUID distributorId, UUID dealerIdOrNull, Money hourlyRate, LocalDate validFrom) {
        return new LaborRate(UUID.randomUUID(), distributorId, dealerIdOrNull, hourlyRate, validFrom);
    }

    public boolean isDefault() {
        return dealerId == null;
    }

    /**
     * Belirli bir bayi ve tarih için geçerli ücret. Kural: o tarihte yürürlükte olan bayiye özel ücret
     * varsa o, yoksa varsayılan ücret; her ikisinde de yürürlük tarihi en yeni olan.
     */
    public static Optional<LaborRate> effective(Collection<LaborRate> rates, UUID dealerId, LocalDate on) {
        Comparator<LaborRate> newest = Comparator.comparing(LaborRate::validFrom);
        Optional<LaborRate> dealerSpecific = rates.stream()
                .filter(r -> dealerId != null && dealerId.equals(r.dealerId()) && !r.validFrom().isAfter(on))
                .max(newest);
        if (dealerSpecific.isPresent()) {
            return dealerSpecific;
        }
        return rates.stream()
                .filter(r -> r.isDefault() && !r.validFrom().isAfter(on))
                .max(newest);
    }
}
