package com.motobayi.catalog.adapter.out.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

interface BrandJpa extends JpaRepository<BrandEntity, UUID> {

    List<BrandEntity> findByDistributorIdInOrderByName(Collection<UUID> distributorIds);

    List<BrandEntity> findAllByOrderByName();

    boolean existsByDistributorIdAndCode(UUID distributorId, String code);
}

interface VehicleModelJpa extends JpaRepository<VehicleModelEntity, UUID> {

    List<VehicleModelEntity> findByBrandIdInOrderByName(Collection<UUID> brandIds);

    boolean existsByBrandIdAndCode(UUID brandId, String code);
}

interface PartGroupJpa extends JpaRepository<PartGroupEntity, UUID> {

    List<PartGroupEntity> findByDistributorIdInOrderByName(Collection<UUID> distributorIds);

    List<PartGroupEntity> findAllByOrderByName();

    boolean existsByDistributorIdAndCode(UUID distributorId, String code);
}

interface PartJpa extends JpaRepository<PartEntity, UUID>, JpaSpecificationExecutor<PartEntity> {

    boolean existsByDistributorIdAndCode(UUID distributorId, String code);
}

interface LaborOperationJpa extends JpaRepository<LaborOperationEntity, UUID> {

    List<LaborOperationEntity> findByDistributorId(UUID distributorId);

    boolean existsByDistributorIdAndCode(UUID distributorId, String code);
}

interface LaborRateJpa extends JpaRepository<LaborRateEntity, UUID> {

    List<LaborRateEntity> findByDistributorId(UUID distributorId);
}

interface WarrantyRuleJpa extends JpaRepository<WarrantyRuleEntity, UUID> {

    List<WarrantyRuleEntity> findByModelId(UUID modelId);
}

interface DistributorPolicyJpa extends JpaRepository<DistributorPolicyEntity, UUID> {
}
