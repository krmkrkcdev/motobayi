package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.application.port.BrandRepository;
import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
class BrandRepositoryAdapter implements BrandRepository {

    private final BrandJpa brands;
    private final VehicleModelJpa models;

    BrandRepositoryAdapter(BrandJpa brands, VehicleModelJpa models) {
        this.brands = brands;
        this.models = models;
    }

    @Override
    public List<Brand> findBrands(Set<UUID> distributorIdsOrNull) {
        if (distributorIdsOrNull != null && distributorIdsOrNull.isEmpty()) {
            return List.of();
        }
        var entities = distributorIdsOrNull == null ? brands.findAllByOrderByName()
                : brands.findByDistributorIdInOrderByName(distributorIdsOrNull);
        return entities.stream().map(BrandEntity::toDomain).toList();
    }

    @Override
    public List<Brand> findBrandsById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : brands.findAllById(ids).stream().map(BrandEntity::toDomain).toList();
    }

    @Override
    public Optional<Brand> findBrand(UUID id) {
        return brands.findById(id).map(BrandEntity::toDomain);
    }

    @Override
    public boolean brandCodeExists(UUID distributorId, String code) {
        return brands.existsByDistributorIdAndCode(distributorId, code);
    }

    @Override
    public void save(Brand brand) {
        BrandEntity entity = brands.findById(brand.id()).orElse(null);
        if (entity == null) {
            entity = BrandEntity.newFrom(brand);
        } else {
            if (entity.version() != brand.version()) {
                throw new ConcurrencyConflictException("Marka", brand.code());
            }
            entity.apply(brand);
        }
        brands.saveAndFlush(entity);
    }

    @Override
    public List<VehicleModel> findModelsOfBrands(Collection<UUID> brandIds) {
        return brandIds.isEmpty() ? List.of()
                : models.findByBrandIdInOrderByName(brandIds).stream().map(VehicleModelEntity::toDomain).toList();
    }

    @Override
    public List<VehicleModel> findModelsById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : models.findAllById(ids).stream().map(VehicleModelEntity::toDomain).toList();
    }

    @Override
    public Optional<VehicleModel> findModel(UUID id) {
        return models.findById(id).map(VehicleModelEntity::toDomain);
    }

    @Override
    public boolean modelCodeExists(UUID brandId, String code) {
        return models.existsByBrandIdAndCode(brandId, code);
    }

    @Override
    public void save(VehicleModel model) {
        VehicleModelEntity entity = models.findById(model.id()).orElse(null);
        if (entity == null) {
            entity = VehicleModelEntity.newFrom(model);
        } else {
            if (entity.version() != model.version()) {
                throw new ConcurrencyConflictException("Model", model.code());
            }
            entity.apply(model);
        }
        models.saveAndFlush(entity);
    }
}
