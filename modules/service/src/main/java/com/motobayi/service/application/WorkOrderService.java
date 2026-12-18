package com.motobayi.service.application;

import com.motobayi.catalog.api.PartCatalog;
import com.motobayi.catalog.api.PartSummary;
import com.motobayi.catalog.api.ServiceCatalog;
import com.motobayi.catalog.api.ServiceCatalog.LaborPrice;
import com.motobayi.catalog.api.ServiceCatalog.WarrantyCoverage;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.inventory.api.ConsumedStock;
import com.motobayi.inventory.api.StockReservations;
import com.motobayi.service.application.ServiceViews.WorkOrderView;
import com.motobayi.service.application.port.CustomerRepository;
import com.motobayi.service.application.port.WorkOrderRepository;
import com.motobayi.service.application.port.WorkOrderRepository.Summary;
import com.motobayi.service.domain.Customer;
import com.motobayi.service.domain.Payer;
import com.motobayi.service.domain.ServiceScope;
import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.service.domain.WorkOrderStatus;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * İş emri kullanım senaryoları. Kural kontrolü {@link WorkOrder}'da; bu sınıf dış dünyayı (katalog, stok) bağlar.
 * Her değiştiren işlem istemcinin gördüğü sürümü ister: iki kişi aynı iş emrini aynı anda değiştirirse ikincisi 409 alır.
 */
@Service
public class WorkOrderService {

    static final String RESERVATION_TYPE = "WORK_ORDER";

    private final WorkOrderRepository workOrders;
    private final VehicleService vehicles;
    private final CustomerRepository customers;
    private final ServiceCatalog catalog;
    private final PartCatalog parts;
    private final StockReservations stock;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public WorkOrderService(WorkOrderRepository workOrders, VehicleService vehicles, CustomerRepository customers,
                            ServiceCatalog catalog, PartCatalog parts, StockReservations stock,
                            OrganizationDirectory organizations, Clock clock) {
        this.workOrders = workOrders;
        this.vehicles = vehicles;
        this.customers = customers;
        this.catalog = catalog;
        this.parts = parts;
        this.stock = stock;
        this.organizations = organizations;
        this.clock = clock;
    }

    public enum Action { START_DIAGNOSIS, REQUEST_APPROVAL, CUSTOMER_APPROVAL, CHECK_PARTS, REVISE, COMPLETE, DELIVER, CANCEL }

    @Transactional
    public WorkOrderView open(ServiceScope scope, UUID userId, UUID vehicleId, UUID customerId, UUID warehouseId,
                              int km, String complaint) {
        UUID dealerId = scope.requireDealer();
        Vehicle vehicle = vehicles.get(vehicleId);
        scope.requireWorksWith(vehicle.distributorId());
        customers.findById(customerId).filter(c -> c.dealerId().equals(dealerId))
                .orElseThrow(() -> new DomainException("work-order.invalid-customer", "Müşteri bu bayiye ait değil"));
        if (!stock.warehouseOwner(warehouseId).map(dealerId::equals).orElse(false)) {
            throw new DomainException("work-order.invalid-warehouse", "Depo bu bayiye ait değil");
        }
        Vehicle updated = vehicles.save(vehicle.recordKm(km));
        String number = "IE-%d-%06d".formatted(Year.now(clock).getValue(), workOrders.nextNumber());
        WorkOrder wo = WorkOrder.open(number, dealerId, updated, customerId, warehouseId, complaint, userId, clock.instant());
        return view(scope, workOrders.save(wo));
    }

    @Transactional
    public WorkOrderView addLabor(ServiceScope scope, UUID id, long version, UUID operationId, Payer payer) {
        WorkOrder wo = loadForChange(scope, id, version);
        Vehicle vehicle = vehicles.get(wo.vehicleId());
        LaborPrice price = catalog.laborPrice(operationId, vehicle.modelId(), wo.dealerId(), today());
        if (payer == Payer.WARRANTY) {
            requireWarranty(vehicle, wo, null);
        }
        wo.addLine(WorkOrderLine.labor(price.operationId(), price.code(), price.name(), price.hours(), price.hourlyRate(),
                catalog.policy(wo.distributorId()).laborVatRate(), payer));
        return view(scope, workOrders.save(wo));
    }

    /** Parça satırı eklenince stokta rezerve edilir; stok yetmezse satır "rezervesiz" eklenir (parça bekliyor). */
    @Transactional
    public WorkOrderView addPart(ServiceScope scope, UUID id, long version, UUID partId, int quantity, Payer payer) {
        WorkOrder wo = loadForChange(scope, id, version);
        Vehicle vehicle = vehicles.get(wo.vehicleId());
        PartSummary part = Optional.ofNullable(parts.findAll(List.of(partId)).get(partId))
                .orElseThrow(() -> new NotFoundException("part", partId));
        if (!part.distributorId().equals(wo.distributorId())) {
            throw new DomainException("work-order.part-other-brand", "Parça aracın markasının kataloğunda değil: " + part.code());
        }
        if (!part.active()) {
            throw new DomainException("work-order.part-inactive", "Pasif parça kullanılamaz: " + part.code());
        }
        if (!part.fits(vehicle.modelId())) {
            throw new DomainException("work-order.part-not-fit", "Parça bu modele uymuyor: " + part.code());
        }
        if (payer == Payer.WARRANTY) {
            requireWarranty(vehicle, wo, part.partGroupId());
        }
        WorkOrderLine line = WorkOrderLine.part(part.id(), part.code(), part.name(), quantity, part.listPrice(), part.vatRate(),
                payer, part.partGroupId());
        wo.addLine(line);   // önce kural (satır eklenebilir mi), sonra stok
        stock.tryReserve(wo.warehouseId(), partId, quantity, RESERVATION_TYPE, wo.id())
                .ifPresent(reservationId -> wo.replaceLine(line.reserved(reservationId)));
        return view(scope, workOrders.save(wo));
    }

    @Transactional
    public WorkOrderView removeLine(ServiceScope scope, UUID id, long version, UUID lineId) {
        WorkOrder wo = loadForChange(scope, id, version);
        WorkOrderLine removed = wo.removeLine(lineId);
        if (removed.reservationId() != null) {
            stock.release(removed.reservationId());
        }
        return view(scope, workOrders.save(wo));
    }

    @Transactional
    public WorkOrderView act(ServiceScope scope, UUID userId, UUID id, long version, Action action, String text) {
        WorkOrder wo = loadForChange(scope, id, version);
        switch (action) {
            case START_DIAGNOSIS -> wo.startDiagnosis();
            case REQUEST_APPROVAL -> wo.requestCustomerApproval(text);
            case CUSTOMER_APPROVAL -> wo.recordCustomerApproval(text, clock.instant());
            case CHECK_PARTS -> checkParts(wo);
            case REVISE -> wo.revise();
            case COMPLETE -> complete(wo, userId);
            case DELIVER -> wo.deliver();
            case CANCEL -> cancel(wo, text);
        }
        return view(scope, workOrders.save(wo));
    }

    @Transactional(readOnly = true)
    public WorkOrderView get(ServiceScope scope, UUID id) {
        WorkOrder wo = load(id);
        scope.requireCanView(wo);
        return view(scope, wo);
    }

    @Transactional(readOnly = true)
    public PageResult<Summary> list(ServiceScope scope, Collection<WorkOrderStatus> statuses, String text, PageQuery page) {
        var query = switch (scope.organizationType()) {
            case DEALER -> new WorkOrderRepository.Query(Set.of(scope.organizationId()), null, statuses, text);
            case DISTRIBUTOR -> new WorkOrderRepository.Query(scope.linkedOrganizationIds(), scope.organizationId(), statuses, text);
            case PLATFORM -> new WorkOrderRepository.Query(null, null, statuses, text);
        };
        PageResult<Summary> result = workOrders.search(query, page);
        Map<UUID, String> dealerNames = organizations.findAll(result.content().stream().map(Summary::dealerId).distinct().toList())
                .stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
        // Müşteri adı kişisel veridir: yalnızca iş emrinin sahibi bayi görür.
        return result.map(s -> s.with(dealerNames.get(s.dealerId()),
                scope.seesDealerPrivateData(s.dealerId()) ? s.customerName() : null));
    }

    // --- yardımcılar ---

    /** Parça bekleyen iş emrinde eksik satırlar için tekrar rezervasyon dener; hepsi tamamsa işleme geçer. */
    private void checkParts(WorkOrder wo) {
        for (WorkOrderLine line : wo.lines()) {
            if (line.awaitingStock()) {
                stock.tryReserve(wo.warehouseId(), line.itemId(), line.partQuantity(), RESERVATION_TYPE, wo.id())
                        .ifPresent(r -> wo.replaceLine(line.reserved(r)));
            }
        }
        if (!wo.resumeIfPartsReady()) {
            throw new DomainException("work-order.parts-still-missing", "Hâlâ stokta olmayan parçalar var");
        }
    }

    /** Tamamlanınca rezerve parçalar FIFO ile stoktan düşülür; maliyet satıra yazılır (karlılık için). */
    private void complete(WorkOrder wo, UUID userId) {
        wo.complete(clock.instant());
        for (WorkOrderLine line : wo.lines()) {
            if (line.type() == WorkOrderLine.Type.PART) {
                ConsumedStock consumed = stock.consume(line.reservationId(), userId, wo.number());
                wo.replaceLine(line.consumed(consumed.totalCost()));
            }
        }
    }

    private void cancel(WorkOrder wo, String reason) {
        wo.cancel(reason, clock.instant());
        wo.lines().stream().filter(l -> l.reservationId() != null).forEach(l -> stock.release(l.reservationId()));
    }

    private void requireWarranty(Vehicle vehicle, WorkOrder wo, UUID partGroupIdOrNull) {
        WarrantyCoverage c = catalog.warranty(vehicle.modelId(), partGroupIdOrNull, vehicle.warrantyStart(), today(), wo.km());
        if (!c.covered()) {
            String why = switch (c.reason()) {
                case "TIME_EXPIRED" -> "garanti süresi " + c.expiresOn() + " tarihinde doldu";
                case "KM_EXCEEDED" -> "km sınırı (%,d) aşıldı".formatted(c.maxKm());
                default -> "bu model için garanti kuralı tanımlı değil";
            };
            throw new DomainException("work-order.warranty-not-covered", "Garanti kapsamında değil: " + why);
        }
    }

    private WorkOrder loadForChange(ServiceScope scope, UUID id, long expectedVersion) {
        WorkOrder wo = load(id);
        scope.requireCanView(wo);
        scope.requireDealerOwner(wo.dealerId());
        if (wo.version() != expectedVersion) {
            throw new ConcurrencyConflictException("İş emri", wo.number());
        }
        return wo;
    }

    private WorkOrder load(UUID id) {
        return workOrders.findById(id).orElseThrow(() -> new NotFoundException("work-order", id));
    }

    private WorkOrderView view(ServiceScope scope, WorkOrder wo) {
        boolean privateVisible = scope.seesDealerPrivateData(wo.dealerId());
        Customer customer = privateVisible ? customers.findById(wo.customerId()).orElse(null) : null;
        String dealerName = organizations.findAll(List.of(wo.dealerId())).stream().findFirst().map(OrganizationRef::name).orElse(null);
        return new WorkOrderView(wo, vehicles.view(vehicles.get(wo.vehicleId())), customer, dealerName, privateVisible);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }
}
