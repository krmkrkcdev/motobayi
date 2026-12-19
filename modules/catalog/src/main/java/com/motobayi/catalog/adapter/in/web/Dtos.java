package com.motobayi.catalog.adapter.in.web;

import com.motobayi.catalog.application.Views.BrandView;
import com.motobayi.catalog.application.Views.LaborOperationView;
import com.motobayi.catalog.application.Views.LaborQuote;
import com.motobayi.catalog.application.Views.LaborRateView;
import com.motobayi.catalog.application.Views.ModelRef;
import com.motobayi.catalog.application.Views.PartView;
import com.motobayi.catalog.application.Views.WarrantyRuleView;
import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.DistributorPolicy;
import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.PhotoPolicy;
import com.motobayi.catalog.domain.Unit;
import com.motobayi.catalog.domain.VehicleCategory;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.catalog.domain.WarrantyDecision;
import com.motobayi.catalog.domain.WarrantyRule;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Katalog API sözleşmesi. Para tutarları JSON'da sayı (TRY, 2 hane), para birimi ayrı alan. */
final class Dtos {

    // --- Marka / model / grup ---

    record ModelDto(UUID id, UUID brandId, String code, String name, VehicleCategory category, Integer engineCc,
                    boolean active, long version) {
        static ModelDto of(VehicleModel m) {
            return new ModelDto(m.id(), m.brandId(), m.code(), m.name(), m.category(), m.engineCc(), m.active(), m.version());
        }
    }

    record BrandDto(UUID id, UUID distributorId, String code, String name, boolean active, long version, List<ModelDto> models) {
        static BrandDto of(BrandView v) {
            Brand b = v.brand();
            return new BrandDto(b.id(), b.distributorId(), b.code(), b.name(), b.active(), b.version(),
                    v.models().stream().map(ModelDto::of).toList());
        }
    }

    record CreateBrandRequest(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 100) String name) {
    }

    record UpdateBrandRequest(@NotBlank @Size(max = 100) String name, boolean active, @NotNull Long version) {
    }

    record CreateModelRequest(@NotNull UUID brandId, @NotBlank @Size(max = 40) String code,
                              @NotBlank @Size(max = 100) String name, @NotNull VehicleCategory category, Integer engineCc) {
    }

    record UpdateModelRequest(@NotBlank @Size(max = 100) String name, @NotNull VehicleCategory category, Integer engineCc,
                              boolean active, @NotNull Long version) {
    }

    record PartGroupDto(UUID id, UUID distributorId, String code, String name) {
        static PartGroupDto of(PartGroup g) {
            return new PartGroupDto(g.id(), g.distributorId(), g.code(), g.name());
        }
    }

    record CreatePartGroupRequest(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 100) String name) {
    }

    // --- Parça ---

    record PartDto(UUID id, UUID distributorId, String code, String name, UUID partGroupId, String partGroupName,
                   Unit unit, BigDecimal listPrice, String currency, BigDecimal vatRate, BigDecimal priceWithVat,
                   boolean universal, List<ModelRef> fitModels, boolean active, long version) {
        static PartDto of(PartView v) {
            var p = v.part();
            return new PartDto(p.id(), p.distributorId(), p.code(), p.name(), p.partGroupId(),
                    v.group() == null ? null : v.group().name(), p.unit(), p.listPrice().amount(),
                    p.listPrice().currency().getCurrencyCode(), p.vatRate(), p.priceWithVat().amount(),
                    p.universal(), v.fitModels(), p.active(), p.version());
        }
    }

    record PartRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 200) String name,
            @NotNull UUID partGroupId,
            @NotNull Unit unit,
            @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal listPrice,
            @NotNull BigDecimal vatRate,
            boolean universal,
            Set<UUID> fitModelIds,
            boolean active,
            Long version) {
    }

    // --- İşçilik ---

    record LaborOperationDto(UUID id, UUID distributorId, String code, String name, BigDecimal defaultHours,
                             Map<UUID, BigDecimal> hoursByModel, BigDecimal hoursForModel, boolean active, long version) {
        static LaborOperationDto of(LaborOperationView v) {
            LaborOperation op = v.operation();
            return new LaborOperationDto(op.id(), op.distributorId(), op.code(), op.name(), op.defaultHours(),
                    op.hoursByModel(), v.hoursForModel(), op.active(), op.version());
        }

        static LaborOperationDto of(LaborOperation op) {
            return of(new LaborOperationView(op, null));
        }
    }

    record CreateLaborOperationRequest(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 200) String name,
                                       @NotNull @Digits(integer = 3, fraction = 2) BigDecimal defaultHours) {
    }

    record UpdateLaborOperationRequest(@NotBlank @Size(max = 200) String name,
                                       @NotNull @Digits(integer = 3, fraction = 2) BigDecimal defaultHours,
                                       @NotNull Map<UUID, @NotNull @Digits(integer = 3, fraction = 2) BigDecimal> hoursByModel,
                                       boolean active, @NotNull Long version) {
    }

    record LaborRateDto(UUID id, UUID distributorId, UUID dealerId, String dealerName, BigDecimal hourlyRate,
                        String currency, LocalDate validFrom) {
        static LaborRateDto of(LaborRateView v) {
            var r = v.rate();
            return new LaborRateDto(r.id(), r.distributorId(), r.dealerId(), v.dealerName(), r.hourlyRate().amount(),
                    r.hourlyRate().currency().getCurrencyCode(), r.validFrom());
        }
    }

    record CreateLaborRateRequest(UUID dealerId,
                                  @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal hourlyRate,
                                  @NotNull LocalDate validFrom) {
    }

    record LaborQuoteDto(UUID operationId, String operationName, ModelRef model, BigDecimal hours,
                         BigDecimal hourlyRate, boolean dealerSpecificRate, LocalDate rateValidFrom,
                         BigDecimal netAmount, String currency) {
        static LaborQuoteDto of(LaborQuote q) {
            return new LaborQuoteDto(q.operation().id(), q.operation().name(), q.model(), q.hours(),
                    q.rateUsed().hourlyRate().amount(), !q.rateUsed().isDefault(), q.rateUsed().validFrom(),
                    q.netAmount().amount(), q.netAmount().currency().getCurrencyCode());
        }
    }

    // --- Garanti ---

    record WarrantyRuleDto(UUID id, UUID modelId, UUID partGroupId, String partGroupName, int months, Integer maxKm, long version) {
        static WarrantyRuleDto of(WarrantyRuleView v) {
            WarrantyRule r = v.rule();
            return new WarrantyRuleDto(r.id(), r.modelId(), r.partGroupId(), v.partGroupName(), r.months(), r.maxKm(), r.version());
        }

        static WarrantyRuleDto of(WarrantyRule r) {
            return of(new WarrantyRuleView(r, null));
        }
    }

    record CreateWarrantyRuleRequest(@NotNull UUID modelId, UUID partGroupId,
                                     @NotNull @Min(1) @Max(120) Integer months, @Min(1) Integer maxKm) {
    }

    record UpdateWarrantyRuleRequest(@NotNull @Min(1) @Max(120) Integer months, @Min(1) Integer maxKm, @NotNull Long version) {
    }

    record WarrantyDecisionDto(boolean covered, WarrantyDecision.Reason reason, LocalDate expiresOn, Integer maxKm,
                               UUID appliedRuleId, boolean partGroupSpecific) {
        static WarrantyDecisionDto of(WarrantyDecision d) {
            var rule = d.appliedRule();
            return new WarrantyDecisionDto(d.covered(), d.reason(), d.expiresOn(), d.maxKm(),
                    rule == null ? null : rule.id(), rule != null && rule.partGroupId() != null);
        }
    }

    // --- Politika ---

    record PolicyDto(UUID distributorId, boolean preApprovalRequired, PhotoPolicy photoPolicy, BigDecimal laborVatRate,
                     int claimSubmissionDays, long version) {
        static PolicyDto of(DistributorPolicy p) {
            return new PolicyDto(p.distributorId(), p.preApprovalRequired(), p.photoPolicy(), p.laborVatRate(),
                    p.claimSubmissionDays(), p.version());
        }
    }

    record UpdatePolicyRequest(boolean preApprovalRequired, @NotNull PhotoPolicy photoPolicy, BigDecimal laborVatRate,
                               Integer claimSubmissionDays, @NotNull Long version) {
    }

    private Dtos() {
    }
}
