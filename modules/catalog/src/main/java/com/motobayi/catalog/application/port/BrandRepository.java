package com.motobayi.catalog.application.port;

import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.VehicleModel;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Marka ve modeller (model, markanın alt kaydıdır). {@code distributorIdsOrNull == null}: hepsi. */
public interface BrandRepository {

    List<Brand> findBrands(Set<UUID> distributorIdsOrNull);

    List<Brand> findBrandsById(Collection<UUID> ids);

    Optional<Brand> findBrand(UUID id);

    boolean brandCodeExists(UUID distributorId, String code);

    void save(Brand brand);

    List<VehicleModel> findModelsOfBrands(Collection<UUID> brandIds);

    List<VehicleModel> findModelsById(Collection<UUID> ids);

    Optional<VehicleModel> findModel(UUID id);

    boolean modelCodeExists(UUID brandId, String code);

    void save(VehicleModel model);
}
