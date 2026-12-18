package com.motobayi.catalog.application;

import com.motobayi.catalog.application.Views.WarrantyRuleView;
import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.application.port.WarrantyRuleRepository;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.catalog.domain.WarrantyDecision;
import com.motobayi.catalog.domain.WarrantyRule;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Model bazlı garanti kuralları ve "bu arıza garanti kapsamında mı?" kontrolü. */
@Service
public class WarrantyRuleService {

    private final WarrantyRuleRepository rules;
    private final PartRepository parts;
    private final CatalogReferences refs;

    public WarrantyRuleService(WarrantyRuleRepository rules, PartRepository parts, CatalogReferences refs) {
        this.rules = rules;
        this.parts = parts;
        this.refs = refs;
    }

    @Transactional(readOnly = true)
    public List<WarrantyRuleView> rules(CatalogScope scope, UUID modelId) {
        scope.requireCanRead(refs.distributorOf(refs.model(modelId)));
        List<WarrantyRule> list = rules.findByModel(modelId);
        Map<UUID, PartGroup> groups = parts.findGroupsById(list.stream()
                        .map(WarrantyRule::partGroupId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(PartGroup::id, Function.identity()));
        return list.stream()
                .map(r -> new WarrantyRuleView(r, r.partGroupId() == null ? null : groups.get(r.partGroupId()).name()))
                .sorted(Comparator.comparing((WarrantyRuleView v) -> v.partGroupName() != null)
                        .thenComparing(v -> v.partGroupName() == null ? "" : v.partGroupName(), ModelCatalogService.TURKISH))
                .toList();
    }

    @Transactional
    public WarrantyRule create(CatalogScope scope, UUID modelId, UUID partGroupIdOrNull, int months, Integer maxKm) {
        UUID distributorId = refs.distributorOf(refs.model(modelId));
        scope.requireCanWrite(distributorId);
        if (partGroupIdOrNull != null) {
            refs.requireGroupOf(distributorId, partGroupIdOrNull);
        }
        boolean exists = rules.findByModel(modelId).stream().anyMatch(r -> Objects.equals(r.partGroupId(), partGroupIdOrNull));
        if (exists) {
            throw new DomainException("warranty-rule.duplicate", partGroupIdOrNull == null
                    ? "Bu modelin genel garanti kuralı zaten var" : "Bu parça grubu için kural zaten var");
        }
        WarrantyRule rule = WarrantyRule.create(modelId, partGroupIdOrNull, months, maxKm);
        rules.save(rule);
        return rule;
    }

    @Transactional
    public WarrantyRule update(CatalogScope scope, UUID id, long expectedVersion, int months, Integer maxKm) {
        WarrantyRule rule = load(id);
        scope.requireCanWrite(refs.distributorOf(refs.model(rule.modelId())));
        CatalogReferences.requireVersion("Garanti kuralı", id.toString(), rule.version(), expectedVersion);
        rules.save(rule.withTerms(months, maxKm));
        return load(id);
    }

    /** Yalnızca parça grubu istisnaları silinebilir; modelin genel kuralı silinirse model garantisiz kalırdı. */
    @Transactional
    public void delete(CatalogScope scope, UUID id) {
        WarrantyRule rule = load(id);
        scope.requireCanWrite(refs.distributorOf(refs.model(rule.modelId())));
        if (rule.partGroupId() == null) {
            throw new DomainException("warranty-rule.base-required", "Modelin genel garanti kuralı silinemez, yalnızca değiştirilebilir");
        }
        rules.delete(rule);
    }

    @Transactional(readOnly = true)
    public WarrantyDecision check(CatalogScope scope, UUID modelId, UUID partGroupIdOrNull,
                                  LocalDate warrantyStart, LocalDate serviceDate, int km) {
        VehicleModel model = refs.model(modelId);
        scope.requireCanRead(refs.distributorOf(model));
        if (km < 0) {
            throw new DomainException("warranty.invalid-km", "Km negatif olamaz");
        }
        return WarrantyRule.resolve(rules.findByModel(modelId), partGroupIdOrNull)
                .map(rule -> rule.evaluate(warrantyStart, serviceDate, km))
                .orElseGet(() -> new WarrantyDecision(false, WarrantyDecision.Reason.NO_RULE, null, null, null));
    }

    private WarrantyRule load(UUID id) {
        return rules.findById(id).orElseThrow(() -> new NotFoundException("warranty-rule", id));
    }
}
