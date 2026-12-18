package com.motobayi.catalog.application;

import com.motobayi.catalog.application.Views.ModelRef;
import com.motobayi.catalog.application.Views.PartView;
import com.motobayi.catalog.application.port.BrandRepository;
import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.application.port.PartRepository.PartSearch;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.Part;
import com.motobayi.catalog.domain.Part.PartDetails;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Yedek parçalar: arama (tüm roller) ve bakım (yalnızca sahibi olan distribütör). */
@Service
public class PartCatalogService {

    private final PartRepository parts;
    private final BrandRepository brands;
    private final CatalogReferences refs;

    public PartCatalogService(PartRepository parts, BrandRepository brands, CatalogReferences refs) {
        this.parts = parts;
        this.brands = brands;
        this.refs = refs;
    }

    @Transactional(readOnly = true)
    public PageResult<PartView> search(CatalogScope scope, String text, UUID distributorIdOrNull, UUID groupId,
                                       UUID modelId, Boolean active, PageQuery page) {
        String normalized = text == null || text.isBlank() ? null : text.trim();
        PageResult<Part> result = parts.search(new PartSearch(
                ModelCatalogService.filter(scope, distributorIdOrNull), normalized, groupId, modelId, active), page);
        return views(result);
    }

    @Transactional(readOnly = true)
    public PartView get(CatalogScope scope, UUID id) {
        Part part = load(id);
        scope.requireCanRead(part.distributorId());
        return views(new PageResult<>(List.of(part), 0, 1, 1)).content().getFirst();
    }

    @Transactional
    public PartView create(CatalogScope scope, String code, PartDetails details) {
        UUID distributorId = scope.ownDistributorId();
        requireReferences(distributorId, details);
        Part part = Part.create(distributorId, code, details);
        if (parts.codeExists(distributorId, part.code())) {
            throw new DomainException("part.code-taken", "Bu kodla bir parça var: " + part.code());
        }
        parts.save(part);
        return get(scope, part.id());
    }

    @Transactional
    public PartView update(CatalogScope scope, UUID id, long expectedVersion, PartDetails details) {
        Part part = load(id);
        scope.requireCanWrite(part.distributorId());
        CatalogReferences.requireVersion("Parça", part.code(), part.version(), expectedVersion);
        requireReferences(part.distributorId(), details);
        part.update(details);
        parts.save(part);
        return get(scope, id);
    }

    private void requireReferences(UUID distributorId, PartDetails details) {
        if (details.partGroupId() != null) {
            refs.requireGroupOf(distributorId, details.partGroupId());
        }
        if (!details.universal() && details.fitModelIds() != null) {
            refs.requireModelsOf(distributorId, details.fitModelIds());
        }
    }

    private Part load(UUID id) {
        return parts.findById(id).orElseThrow(() -> new NotFoundException("part", id));
    }

    /** Sayfadaki parçaların grup ve model adlarını iki toplu sorguyla getirir (parça başına sorgu yok: N+1 önlemi). */
    private PageResult<PartView> views(PageResult<Part> page) {
        Set<UUID> groupIds = page.content().stream().map(Part::partGroupId).collect(Collectors.toSet());
        Set<UUID> modelIds = page.content().stream().flatMap(p -> p.fitModelIds().stream()).collect(Collectors.toSet());
        Map<UUID, PartGroup> groups = parts.findGroupsById(groupIds).stream()
                .collect(Collectors.toMap(PartGroup::id, Function.identity()));
        Map<UUID, VehicleModel> models = modelIds.isEmpty() ? Map.of() : brands.findModelsById(modelIds).stream()
                .collect(Collectors.toMap(VehicleModel::id, Function.identity()));
        return page.map(p -> new PartView(p, groups.get(p.partGroupId()), p.fitModelIds().stream()
                .map(models::get)
                .map(ModelRef::of)
                .sorted(Comparator.comparing(ModelRef::code))
                .toList()));
    }
}
