package com.motobayi.catalog.application;

import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.LaborRate;
import com.motobayi.catalog.domain.Part;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.catalog.domain.WarrantyRule;
import com.motobayi.shared.domain.Money;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Uygulama katmanının ekranlara/API'ye döndürdüğü okuma modelleri (domain nesnesi + gösterim için gereken adlar). */
public final class Views {

    public record BrandView(Brand brand, List<VehicleModel> models) {
    }

    public record ModelRef(UUID id, String code, String name) {
        static ModelRef of(VehicleModel m) {
            return new ModelRef(m.id(), m.code(), m.name());
        }
    }

    public record PartView(Part part, PartGroup group, List<ModelRef> fitModels) {
    }

    /** @param hoursForModel istenen model için standart süre; model verilmediyse null */
    public record LaborOperationView(LaborOperation operation, BigDecimal hoursForModel) {
    }

    public record LaborRateView(LaborRate rate, String dealerName) {
    }

    /** İşçilik fiyatı: standart süre × o gün geçerli saat ücreti (KDV hariç). */
    public record LaborQuote(LaborOperation operation, ModelRef model, BigDecimal hours, LaborRate rateUsed, Money netAmount) {
    }

    public record WarrantyRuleView(WarrantyRule rule, String partGroupName) {
    }

    public record DistributorView(UUID id, String name) {
    }

    private Views() {
    }
}
