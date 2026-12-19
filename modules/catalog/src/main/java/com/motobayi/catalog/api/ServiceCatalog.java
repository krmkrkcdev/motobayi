package com.motobayi.catalog.api;

import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * İş emri ve garanti modüllerinin katalogdan ihtiyaç duyduğu sorgular. Kiracı kontrolü yapmaz:
 * çağıran modül, kullanıcının bu distribütörle çalıştığını kendisi doğrular.
 */
public interface ServiceCatalog {

    Optional<ModelSummary> model(UUID modelId);

    /** Verilen distribütörlerin aktif modelleri (araç kaydında model seçimi için). */
    List<ModelSummary> models(java.util.Collection<UUID> distributorIds);

    /**
     * İşçilik fiyatı: operasyonun bu modeldeki standart süresi × bayi için o tarihte geçerli saat ücreti.
     *
     * @throws com.motobayi.shared.domain.DomainException operasyon başka distribütörün ya da tanımlı ücret yoksa
     */
    LaborPrice laborPrice(UUID operationId, UUID modelId, UUID dealerId, LocalDate date);

    WarrantyCoverage warranty(UUID modelId, UUID partGroupIdOrNull, LocalDate warrantyStart, LocalDate serviceDate, int km);

    ServicePolicy policy(UUID distributorId);

    record ModelSummary(UUID id, UUID distributorId, UUID brandId, String brandName, String code, String name, boolean active) {
    }

    record LaborPrice(UUID operationId, UUID distributorId, String code, String name, BigDecimal hours, Money hourlyRate) {
    }

    /** @param reason COVERED, TIME_EXPIRED, KM_EXCEEDED ya da NO_RULE */
    record WarrantyCoverage(boolean covered, String reason, LocalDate expiresOn, Integer maxKm) {
    }

    /**
     * @param photoPolicy         REQUIRED, OPTIONAL ya da NONE
     * @param claimSubmissionDays garanti başvurusu, iş emri tamamlandıktan sonra en geç kaç gün içinde gönderilmeli
     */
    record ServicePolicy(boolean preApprovalRequired, String photoPolicy, BigDecimal laborVatRate, int claimSubmissionDays) {
    }
}
