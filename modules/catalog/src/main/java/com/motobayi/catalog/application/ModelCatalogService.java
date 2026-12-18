package com.motobayi.catalog.application;

import com.motobayi.catalog.application.Views.BrandView;
import com.motobayi.catalog.application.Views.DistributorView;
import com.motobayi.catalog.application.port.BrandRepository;
import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.domain.Brand;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.VehicleCategory;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.shared.domain.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Distribütörler, markalar, modeller ve parça grupları. */
@Service
public class ModelCatalogService {

    static final Collator TURKISH = Collator.getInstance(Locale.forLanguageTag("tr-TR"));

    private final BrandRepository brands;
    private final PartRepository parts;
    private final CatalogReferences refs;
    private final OrganizationDirectory organizations;

    public ModelCatalogService(BrandRepository brands, PartRepository parts, CatalogReferences refs,
                               OrganizationDirectory organizations) {
        this.brands = brands;
        this.parts = parts;
        this.refs = refs;
        this.organizations = organizations;
    }

    /** Kullanıcının kataloğunu görebildiği distribütörler (ekrandaki distribütör seçicisi için). */
    @Transactional(readOnly = true)
    public List<DistributorView> distributors(CatalogScope scope) {
        List<OrganizationRef> visible = scope.readableDistributors()
                .map(ids -> organizations.findAll(ids))
                .orElseGet(organizations::distributors);
        return visible.stream()
                .map(o -> new DistributorView(o.id(), o.name()))
                .sorted(Comparator.comparing(DistributorView::name, TURKISH))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BrandView> brands(CatalogScope scope, UUID distributorIdOrNull) {
        List<Brand> list = brands.findBrands(filter(scope, distributorIdOrNull));
        Map<UUID, List<VehicleModel>> modelsByBrand = brands.findModelsOfBrands(list.stream().map(Brand::id).toList())
                .stream().collect(Collectors.groupingBy(VehicleModel::brandId));
        return list.stream()
                .map(b -> new BrandView(b, modelsByBrand.getOrDefault(b.id(), List.of())))
                .toList();
    }

    @Transactional
    public BrandView createBrand(CatalogScope scope, String code, String name) {
        Brand brand = Brand.create(scope.ownDistributorId(), code, name);
        if (brands.brandCodeExists(brand.distributorId(), brand.code())) {
            throw new DomainException("brand.code-taken", "Bu kodla bir marka var: " + brand.code());
        }
        brands.save(brand);
        return new BrandView(brand, List.of());
    }

    @Transactional
    public Brand updateBrand(CatalogScope scope, UUID id, long expectedVersion, String name, boolean active) {
        Brand brand = refs.brand(id);
        scope.requireCanWrite(brand.distributorId());
        CatalogReferences.requireVersion("Marka", brand.code(), brand.version(), expectedVersion);
        brand.update(name, active);
        brands.save(brand);
        return refs.brand(id);
    }

    @Transactional
    public VehicleModel createModel(CatalogScope scope, UUID brandId, String code, String name,
                                    VehicleCategory category, Integer engineCc) {
        Brand brand = refs.brand(brandId);
        scope.requireCanWrite(brand.distributorId());
        VehicleModel model = VehicleModel.create(brandId, code, name, category, engineCc);
        if (brands.modelCodeExists(brandId, model.code())) {
            throw new DomainException("model.code-taken", "Bu markada bu kodla bir model var: " + model.code());
        }
        brands.save(model);
        return model;
    }

    @Transactional
    public VehicleModel updateModel(CatalogScope scope, UUID id, long expectedVersion, String name,
                                    VehicleCategory category, Integer engineCc, boolean active) {
        VehicleModel model = refs.model(id);
        scope.requireCanWrite(refs.distributorOf(model));
        CatalogReferences.requireVersion("Model", model.code(), model.version(), expectedVersion);
        model.update(name, category, engineCc, active);
        brands.save(model);
        return refs.model(id);
    }

    @Transactional(readOnly = true)
    public List<PartGroup> partGroups(CatalogScope scope, UUID distributorIdOrNull) {
        return parts.findGroups(filter(scope, distributorIdOrNull));
    }

    @Transactional
    public PartGroup createPartGroup(CatalogScope scope, String code, String name) {
        PartGroup group = PartGroup.create(scope.ownDistributorId(), code, name);
        if (parts.groupCodeExists(group.distributorId(), group.code())) {
            throw new DomainException("part-group.code-taken", "Bu kodla bir parça grubu var: " + group.code());
        }
        parts.save(group);
        return group;
    }

    /** Liste sorgularında distribütör filtresi: istenen tek distribütör ya da kullanıcının görebildiklerinin tümü. */
    static Set<UUID> filter(CatalogScope scope, UUID distributorIdOrNull) {
        if (distributorIdOrNull != null) {
            scope.requireCanRead(distributorIdOrNull);
            return Set.of(distributorIdOrNull);
        }
        return scope.readableDistributors().orElse(null);
    }
}
