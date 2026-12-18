package com.motobayi.catalog.application;

import com.motobayi.catalog.application.port.BrandRepository;
import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Servislerin ortak kullandığı yükleme ve tutarlılık kontrolleri.
 *
 * <p>En önemli kural: bir distribütörün kaydı başka bir distribütörün kaydına bağlanamaz. Ör. Anadolu'nun
 * parçası Ege'nin modeline "uyumlu" işaretlenemez. İstemci başka bir distribütörün model ID'sini gönderse
 * bile burada reddedilir.
 */
@Component
class CatalogReferences {

    private final BrandRepository brands;
    private final PartRepository parts;

    CatalogReferences(BrandRepository brands, PartRepository parts) {
        this.brands = brands;
        this.parts = parts;
    }

    Brand brand(UUID id) {
        return brands.findBrand(id).orElseThrow(() -> new NotFoundException("brand", id));
    }

    VehicleModel model(UUID id) {
        return brands.findModel(id).orElseThrow(() -> new NotFoundException("model", id));
    }

    UUID distributorOf(VehicleModel model) {
        return brand(model.brandId()).distributorId();
    }

    PartGroup group(UUID id) {
        return parts.findGroup(id).orElseThrow(() -> new NotFoundException("part-group", id));
    }

    void requireGroupOf(UUID distributorId, UUID groupId) {
        PartGroup group = parts.findGroup(groupId).orElse(null);
        if (group == null || !group.distributorId().equals(distributorId)) {
            throw new DomainException("catalog.invalid-part-group", "Parça grubu bu distribütöre ait değil");
        }
    }

    /** Verilen modellerin hepsi var ve hepsi bu distribütörün markalarına ait olmalı. */
    void requireModelsOf(UUID distributorId, Collection<UUID> modelIds) {
        if (modelIds.isEmpty()) {
            return;
        }
        Set<UUID> requested = Set.copyOf(modelIds);
        List<VehicleModel> found = brands.findModelsById(requested);
        Map<UUID, Brand> brandsById = brands.findBrandsById(found.stream().map(VehicleModel::brandId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Brand::id, Function.identity()));
        boolean allOwned = found.size() == requested.size()
                && found.stream().allMatch(m -> brandsById.get(m.brandId()).distributorId().equals(distributorId));
        if (!allOwned) {
            throw new DomainException("catalog.invalid-model", "Seçilen modellerden en az biri bu distribütöre ait değil");
        }
    }

    static void requireVersion(String resource, String key, long actual, long expected) {
        if (actual != expected) {
            throw new ConcurrencyConflictException(resource, key);
        }
    }
}
