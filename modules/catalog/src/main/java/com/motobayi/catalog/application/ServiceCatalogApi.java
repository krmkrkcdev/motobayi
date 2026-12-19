package com.motobayi.catalog.application;

import com.motobayi.catalog.api.ServiceCatalog;
import com.motobayi.catalog.application.port.BrandRepository;
import com.motobayi.catalog.application.port.LaborRepository;
import com.motobayi.catalog.application.port.PolicyRepository;
import com.motobayi.catalog.application.port.WarrantyRuleRepository;
import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.DistributorPolicy;
import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.LaborRate;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.catalog.domain.WarrantyDecision;
import com.motobayi.catalog.domain.WarrantyRule;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** {@link ServiceCatalog} uygulaması: katalogun iç modelini diğer modüllere sade kayıtlar olarak açar. */
@Service
class ServiceCatalogApi implements ServiceCatalog {

    private final BrandRepository brands;
    private final LaborRepository labor;
    private final WarrantyRuleRepository warrantyRules;
    private final PolicyRepository policies;

    ServiceCatalogApi(BrandRepository brands, LaborRepository labor, WarrantyRuleRepository warrantyRules, PolicyRepository policies) {
        this.brands = brands;
        this.labor = labor;
        this.warrantyRules = warrantyRules;
        this.policies = policies;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModelSummary> model(UUID modelId) {
        return brands.findModel(modelId).map(m -> summary(m, brands.findBrand(m.brandId()).orElseThrow()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ModelSummary> models(Collection<UUID> distributorIds) {
        if (distributorIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, Brand> byId = brands.findBrands(Set.copyOf(distributorIds)).stream()
                .filter(Brand::active)
                .collect(Collectors.toMap(Brand::id, Function.identity()));
        return brands.findModelsOfBrands(byId.keySet()).stream()
                .filter(VehicleModel::active)
                .map(m -> summary(m, byId.get(m.brandId())))
                .sorted(Comparator.comparing(ModelSummary::brandName).thenComparing(ModelSummary::name))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LaborPrice laborPrice(UUID operationId, UUID modelId, UUID dealerId, LocalDate date) {
        LaborOperation op = labor.findOperation(operationId).orElseThrow(() -> new NotFoundException("labor-operation", operationId));
        ModelSummary model = model(modelId).orElseThrow(() -> new NotFoundException("model", modelId));
        if (!op.distributorId().equals(model.distributorId())) {
            throw new DomainException("labor.model-mismatch", "Bu işçilik operasyonu aracın markasına ait değil");
        }
        if (!op.active()) {
            throw new DomainException("labor.inactive", "Pasif işçilik operasyonu kullanılamaz: " + op.code());
        }
        LaborRate rate = LaborRate.effective(labor.findRates(op.distributorId()), dealerId, date)
                .orElseThrow(() -> new DomainException("labor-rate.not-defined", "Bu tarih için tanımlı saat ücreti yok"));
        return new LaborPrice(op.id(), op.distributorId(), op.code(), op.name(), op.hoursFor(modelId), rate.hourlyRate());
    }

    @Override
    @Transactional(readOnly = true)
    public WarrantyCoverage warranty(UUID modelId, UUID partGroupIdOrNull, LocalDate warrantyStart, LocalDate serviceDate, int km) {
        List<WarrantyRule> rules = warrantyRules.findByModel(modelId);
        WarrantyDecision d = WarrantyRule.resolve(rules, partGroupIdOrNull)
                .map(rule -> rule.evaluate(warrantyStart, serviceDate, km))
                .orElseGet(() -> new WarrantyDecision(false, WarrantyDecision.Reason.NO_RULE, null, null, null));
        return new WarrantyCoverage(d.covered(), d.reason().name(), d.expiresOn(), d.maxKm());
    }

    @Override
    @Transactional(readOnly = true)
    public ServicePolicy policy(UUID distributorId) {
        DistributorPolicy p = policies.find(distributorId).orElseGet(() -> DistributorPolicy.defaultFor(distributorId));
        return new ServicePolicy(p.preApprovalRequired(), p.photoPolicy().name(), p.laborVatRate(), p.claimSubmissionDays());
    }

    private static ModelSummary summary(VehicleModel m, Brand b) {
        return new ModelSummary(m.id(), b.distributorId(), b.id(), b.name(), m.code(), m.name(), m.active() && b.active());
    }
}
