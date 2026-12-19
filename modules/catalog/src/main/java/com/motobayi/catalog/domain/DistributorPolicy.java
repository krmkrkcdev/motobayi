package com.motobayi.catalog.domain;

import com.motobayi.shared.domain.DomainException;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/**
 * Distribütörün bayilerine uyguladığı servis politikası.
 *
 * @param preApprovalRequired true ise iş emrinde teşhisten sonra işe başlamadan önce distribütör onayı gerekir
 * @param photoPolicy         iş emrinde fotoğraf zorunluluğu
 * @param laborVatRate        iş emrindeki işçilik satırlarına uygulanan KDV oranı (%); parçada olduğu gibi koda gömülmez
 * @param claimSubmissionDays garanti başvurusunun, iş emri tamamlandıktan sonra gönderilebileceği gün sayısı
 */
public record DistributorPolicy(UUID distributorId, boolean preApprovalRequired, PhotoPolicy photoPolicy,
                                BigDecimal laborVatRate, int claimSubmissionDays, long version) {

    public static final BigDecimal DEFAULT_LABOR_VAT = new BigDecimal("20");
    public static final int DEFAULT_CLAIM_DAYS = 30;

    public DistributorPolicy {
        Objects.requireNonNull(distributorId);
        Objects.requireNonNull(photoPolicy);
        Objects.requireNonNull(laborVatRate);
        if (Part.ALLOWED_VAT_RATES.stream().noneMatch(r -> r.compareTo(laborVatRate) == 0)) {
            throw new DomainException("policy.invalid-vat-rate", "KDV oranı 0, 1, 10 ya da 20 olmalı");
        }
        if (claimSubmissionDays < 1 || claimSubmissionDays > 365) {
            throw new DomainException("policy.invalid-claim-days", "Başvuru süresi 1 ile 365 gün arasında olmalı");
        }
    }

    /**
     * Distribütör henüz politika tanımlamadıysa geçerli olan varsayılan: ön onay yok, fotoğraf isteğe bağlı,
     * işçilik KDV %20, garanti başvurusu 30 gün içinde.
     */
    public static DistributorPolicy defaultFor(UUID distributorId) {
        return new DistributorPolicy(distributorId, false, PhotoPolicy.OPTIONAL, DEFAULT_LABOR_VAT, DEFAULT_CLAIM_DAYS, 0);
    }

    public DistributorPolicy change(boolean newPreApprovalRequired, PhotoPolicy newPhotoPolicy, BigDecimal newLaborVatRate,
                                    int newClaimSubmissionDays) {
        return new DistributorPolicy(distributorId, newPreApprovalRequired, newPhotoPolicy, newLaborVatRate,
                newClaimSubmissionDays, version);
    }
}
