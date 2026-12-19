package com.motobayi.service.application;

import com.motobayi.catalog.api.ServiceCatalog;
import com.motobayi.catalog.api.ServiceCatalog.ModelSummary;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.service.application.ServiceViews.VehicleView;
import com.motobayi.service.application.port.VehicleRepository;
import com.motobayi.service.domain.ServiceScope;
import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.Vin;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class VehicleService {

    private final VehicleRepository vehicles;
    private final ServiceCatalog catalog;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public VehicleService(VehicleRepository vehicles, ServiceCatalog catalog, OrganizationDirectory organizations, Clock clock) {
        this.vehicles = vehicles;
        this.catalog = catalog;
        this.organizations = organizations;
        this.clock = clock;
    }

    /**
     * Şasi numarasıyla araç arama. Araç tüm platformda tek kayıttır: başka bayide kaydedilmiş bir araç da bulunur,
     * ama yalnızca kullanıcının çalıştığı markalardaysa (başka markanın aracı "bulunamadı" görünür).
     */
    @Transactional(readOnly = true)
    public VehicleView findByVin(ServiceScope scope, String vin) {
        Vehicle vehicle = vehicles.findByVin(Vin.normalize(vin))
                .filter(v -> scope.seesBrand(v.distributorId()))
                .orElseThrow(() -> new NotFoundException("vehicle", vin));
        return view(vehicle);
    }

    @Transactional
    public VehicleView register(ServiceScope scope, String vin, UUID modelId, String plate, LocalDate warrantyStart, int km) {
        UUID dealerId = scope.requireDealer();
        ModelSummary model = catalog.model(modelId).filter(ModelSummary::active)
                .orElseThrow(() -> new DomainException("vehicle.invalid-model", "Model bulunamadı ya da pasif"));
        scope.requireWorksWith(model.distributorId());
        Vehicle vehicle = Vehicle.register(vin, modelId, model.distributorId(), plate, warrantyStart, km, dealerId, LocalDate.now(clock));
        if (vehicles.findByVin(vehicle.vin()).isPresent()) {
            throw new DomainException("vehicle.vin-taken", "Bu şasi numarasıyla kayıtlı bir araç var: " + vehicle.vin());
        }
        return new VehicleView(vehicles.save(vehicle), model);
    }

    /** Araç kaydında seçilebilecek modeller: kullanıcının çalıştığı distribütörlerin aktif modelleri. */
    @Transactional(readOnly = true)
    public List<ModelSummary> models(ServiceScope scope) {
        return catalog.models(visibleDistributors(scope));
    }

    VehicleView view(Vehicle vehicle) {
        return new VehicleView(vehicle, catalog.model(vehicle.modelId()).orElseThrow());
    }

    /** Aracı yalnızca markasını görebilen kullanıcıya döner; diğerleri için "bulunamadı". */
    Vehicle getVisible(ServiceScope scope, UUID id) {
        Vehicle v = get(id);
        if (!scope.seesBrand(v.distributorId())) {
            throw new NotFoundException("vehicle", id);
        }
        return v;
    }

    Vehicle get(UUID id) {
        return vehicles.findById(id).orElseThrow(() -> new NotFoundException("vehicle", id));
    }

    Vehicle save(Vehicle vehicle) {
        return vehicles.save(vehicle);
    }

    private Set<UUID> visibleDistributors(ServiceScope scope) {
        return switch (scope.organizationType()) {
            case DEALER -> scope.linkedOrganizationIds();
            case DISTRIBUTOR -> Set.of(scope.organizationId());
            case PLATFORM -> Set.copyOf(organizations.distributors().stream().map(OrganizationRef::id).toList());
        };
    }

}
