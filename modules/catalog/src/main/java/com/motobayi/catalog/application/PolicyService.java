package com.motobayi.catalog.application;

import com.motobayi.catalog.application.port.PolicyRepository;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.DistributorPolicy;
import com.motobayi.catalog.domain.PhotoPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PolicyService {

    private final PolicyRepository policies;

    public PolicyService(PolicyRepository policies) {
        this.policies = policies;
    }

    @Transactional(readOnly = true)
    public DistributorPolicy get(CatalogScope scope, UUID distributorIdOrNull) {
        UUID distributorId = scope.resolveDistributor(distributorIdOrNull);
        return policies.find(distributorId).orElseGet(() -> DistributorPolicy.defaultFor(distributorId));
    }

    @Transactional
    public DistributorPolicy update(CatalogScope scope, long expectedVersion, boolean preApprovalRequired, PhotoPolicy photoPolicy,
                                    java.math.BigDecimal laborVatRateOrNull, Integer claimSubmissionDaysOrNull) {
        UUID distributorId = scope.ownDistributorId();
        DistributorPolicy current = policies.find(distributorId).orElseGet(() -> storeDefault(distributorId));
        CatalogReferences.requireVersion("Servis politikası", distributorId.toString(), current.version(), expectedVersion);
        policies.save(current.change(preApprovalRequired, photoPolicy,
                laborVatRateOrNull == null ? current.laborVatRate() : laborVatRateOrNull,
                claimSubmissionDaysOrNull == null ? current.claimSubmissionDays() : claimSubmissionDaysOrNull));
        return policies.find(distributorId).orElseThrow();
    }

    /**
     * Henüz kaydı olmayan distribütörde önce varsayılanı (sürüm 0) yazar, değişiklik bunun üzerine güncelleme
     * olarak uygulanır ve sürüm 1 olur. Doğrudan değişikliği ekleseydik sürüm 0 kalırdı ve varsayılanı görüp
     * eski sürümle gelen ikinci bir kayıt isteği fark edilmeden üzerine yazardı (kayıp güncelleme).
     */
    private DistributorPolicy storeDefault(UUID distributorId) {
        policies.save(DistributorPolicy.defaultFor(distributorId));
        return policies.find(distributorId).orElseThrow();
    }
}
