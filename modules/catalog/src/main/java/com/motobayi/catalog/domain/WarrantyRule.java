package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Garanti kuralı: model bazında süre (ay) ve km sınırı.
 *
 * <p>{@code partGroupId == null} modelin genel kuralıdır. Parça grubu dolu ise o grup için istisnadır
 * (ör. akü 6 ay, km sınırı yok). Km sınırı {@code null} ise sınırsızdır.
 */
public record WarrantyRule(UUID id, UUID modelId, UUID partGroupId, int months, Integer maxKm, long version) {

    public WarrantyRule {
        Objects.requireNonNull(id);
        Objects.requireNonNull(modelId);
        if (months < 1 || months > 120) {
            throw new DomainException("warranty-rule.invalid-months", "Garanti süresi 1-120 ay olmalı");
        }
        if (maxKm != null && maxKm < 1) {
            throw new DomainException("warranty-rule.invalid-km", "Km sınırı pozitif olmalı (sınırsız için boş bırakın)");
        }
    }

    public static WarrantyRule create(UUID modelId, UUID partGroupIdOrNull, int months, Integer maxKm) {
        return new WarrantyRule(UUID.randomUUID(), modelId, partGroupIdOrNull, months, maxKm, 0);
    }

    public WarrantyRule withTerms(int newMonths, Integer newMaxKm) {
        return new WarrantyRule(id, modelId, partGroupId, newMonths, newMaxKm, version);
    }

    /** Parça grubuna özel kural varsa o, yoksa modelin genel kuralı. */
    public static Optional<WarrantyRule> resolve(Collection<WarrantyRule> rulesOfModel, UUID partGroupId) {
        return rulesOfModel.stream()
                .filter(r -> partGroupId != null && partGroupId.equals(r.partGroupId()))
                .findFirst()
                .or(() -> rulesOfModel.stream().filter(r -> r.partGroupId() == null).findFirst());
    }

    /**
     * Garanti kapsamında mı? Satış (garanti başlangıç) tarihinden itibaren süre ve km sınırı birlikte
     * kontrol edilir; hangisi önce dolarsa garanti biter.
     */
    public WarrantyDecision evaluate(LocalDate warrantyStart, LocalDate serviceDate, int km) {
        if (serviceDate.isBefore(warrantyStart)) {
            throw new DomainException("warranty.service-before-sale", "Servis tarihi satış tarihinden önce olamaz");
        }
        LocalDate expiresOn = warrantyStart.plusMonths(months);
        if (serviceDate.isAfter(expiresOn)) {
            return new WarrantyDecision(false, WarrantyDecision.Reason.TIME_EXPIRED, expiresOn, maxKm, this);
        }
        if (maxKm != null && km > maxKm) {
            return new WarrantyDecision(false, WarrantyDecision.Reason.KM_EXCEEDED, expiresOn, maxKm, this);
        }
        return new WarrantyDecision(true, WarrantyDecision.Reason.COVERED, expiresOn, maxKm, this);
    }
}
