package com.motobayi.inventory.application;

import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.inventory.application.InventoryViews.WarehouseView;
import com.motobayi.inventory.application.port.WarehouseRepository;
import com.motobayi.inventory.domain.InventoryScope;
import com.motobayi.inventory.domain.Warehouse;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouses;
    private final OrganizationDirectory organizations;

    public WarehouseService(WarehouseRepository warehouses, OrganizationDirectory organizations) {
        this.warehouses = warehouses;
        this.organizations = organizations;
    }

    /**
     * Görülebilen depolar. Organizasyon verilirse yalnızca onunkiler. Transfer ekranındaki "alıcı depo" seçimi için
     * {@code includeTransferTargets}: kullanıcının aynı distribütör ağındaki organizasyonların depoları da listelenir.
     */
    @Transactional(readOnly = true)
    public List<WarehouseView> list(InventoryScope scope, UUID organizationIdOrNull, boolean includeTransferTargets) {
        Set<UUID> orgs;
        if (organizationIdOrNull != null) {
            scope.requireCanView(organizationIdOrNull);
            orgs = Set.of(organizationIdOrNull);
        } else if (scope.organizationType() == OrganizationType.PLATFORM) {
            orgs = null;
        } else {
            orgs = new HashSet<>(scope.linkedOrganizationIds());
            orgs.add(scope.organizationId());
            if (includeTransferTargets) {
                orgs.addAll(networkOf(scope.organizationId()));
            }
        }
        List<Warehouse> list = warehouses.findByOrganizations(orgs);
        Map<UUID, String> names = organizations.findAll(list.stream().map(Warehouse::organizationId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
        return list.stream().map(w -> new WarehouseView(w, names.get(w.organizationId()))).toList();
    }

    @Transactional
    public Warehouse create(InventoryScope scope, String code, String name) {
        scope.requireOwner(scope.organizationId());
        Warehouse warehouse = Warehouse.create(scope.organizationId(), code, name, false);
        if (warehouses.codeExists(warehouse.organizationId(), warehouse.code())) {
            throw new DomainException("warehouse.code-taken", "Bu kodla bir depo var: " + warehouse.code());
        }
        warehouses.save(warehouse);
        return warehouse;
    }

    Warehouse get(UUID id) {
        return warehouses.findById(id).orElseThrow(() -> new NotFoundException("warehouse", id));
    }

    /**
     * Organizasyonun "ağı": çalıştığı distribütörler ve o distribütörlerin bayileri.
     * Transfer yalnızca bu ağ içinde yapılabilir (ör. bayi ↔ bayi transferi ortak bir distribütör gerektirir).
     */
    Set<UUID> networkOf(UUID organizationId) {
        Set<UUID> result = new HashSet<>();
        for (UUID distributor : organizations.distributorsOf(organizationId)) {
            result.add(distributor);
            result.addAll(organizations.dealersOf(distributor));
        }
        return result;
    }
}
