package com.motobayi.catalog.application;

import com.motobayi.catalog.application.Views.LaborOperationView;
import com.motobayi.catalog.application.Views.LaborQuote;
import com.motobayi.catalog.application.Views.LaborRateView;
import com.motobayi.catalog.application.Views.ModelRef;
import com.motobayi.catalog.application.port.LaborRepository;
import com.motobayi.catalog.domain.CatalogScope;
import com.motobayi.catalog.domain.LaborOperation;
import com.motobayi.catalog.domain.LaborRate;
import com.motobayi.catalog.domain.VehicleModel;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** İşçilik operasyonları, model bazlı standart süreler, saat ücretleri ve işçilik fiyatı hesaplama. */
@Service
public class LaborCatalogService {

    private final LaborRepository labor;
    private final CatalogReferences refs;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public LaborCatalogService(LaborRepository labor, CatalogReferences refs, OrganizationDirectory organizations, Clock clock) {
        this.labor = labor;
        this.refs = refs;
        this.organizations = organizations;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<LaborOperationView> operations(CatalogScope scope, UUID distributorIdOrNull, UUID modelIdOrNull) {
        UUID distributorId = scope.resolveDistributor(distributorIdOrNull);
        if (modelIdOrNull != null) {
            refs.requireModelsOf(distributorId, List.of(modelIdOrNull));
        }
        return labor.findOperations(distributorId).stream()
                .sorted(Comparator.comparing(LaborOperation::code))
                .map(op -> new LaborOperationView(op, modelIdOrNull == null ? null : op.hoursFor(modelIdOrNull)))
                .toList();
    }

    @Transactional
    public LaborOperation createOperation(CatalogScope scope, String code, String name, BigDecimal defaultHours) {
        LaborOperation op = LaborOperation.create(scope.ownDistributorId(), code, name, defaultHours);
        if (labor.operationCodeExists(op.distributorId(), op.code())) {
            throw new DomainException("labor.code-taken", "Bu kodla bir işçilik operasyonu var: " + op.code());
        }
        labor.save(op);
        return op;
    }

    @Transactional
    public LaborOperation updateOperation(CatalogScope scope, UUID id, long expectedVersion, String name,
                                          BigDecimal defaultHours, Map<UUID, BigDecimal> modelHours, boolean active) {
        LaborOperation op = operation(id);
        scope.requireCanWrite(op.distributorId());
        CatalogReferences.requireVersion("İşçilik operasyonu", op.code(), op.version(), expectedVersion);
        refs.requireModelsOf(op.distributorId(), modelHours.keySet());
        op.update(name, defaultHours, modelHours, active);
        labor.save(op);
        return operation(id);
    }

    /** Bayi yalnızca varsayılan ücreti ve kendisine özel ücreti görür; diğer bayilerin pazarlıklı ücretini görmez. */
    @Transactional(readOnly = true)
    public List<LaborRateView> rates(CatalogScope scope, UUID distributorIdOrNull) {
        UUID distributorId = scope.resolveDistributor(distributorIdOrNull);
        List<LaborRate> visible = labor.findRates(distributorId).stream()
                .filter(r -> r.isDefault() || scope.canSeeDealerRate(r.dealerId()))
                .toList();
        Map<UUID, String> dealerNames = organizations.findAll(visible.stream()
                        .map(LaborRate::dealerId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
        return visible.stream()
                .sorted(Comparator.comparing((LaborRate r) -> r.dealerId() == null ? "" : dealerNames.get(r.dealerId()),
                                ModelCatalogService.TURKISH)
                        .thenComparing(LaborRate::validFrom, Comparator.reverseOrder()))
                .map(r -> new LaborRateView(r, r.dealerId() == null ? null : dealerNames.get(r.dealerId())))
                .toList();
    }

    /**
     * Yeni saat ücreti. Geçmiş tarihli ücret girilemez: geçmişte kesilmiş iş emirlerinin hesabı sonradan değişmesin.
     * Ücret değişikliği, yeni bir yürürlük tarihiyle yeni kayıt eklemektir; eski kayıt silinmez.
     */
    @Transactional
    public LaborRate addRate(CatalogScope scope, UUID dealerIdOrNull, Money hourlyRate, LocalDate validFrom) {
        UUID distributorId = scope.ownDistributorId();
        if (dealerIdOrNull != null && !scope.linkedOrganizationIds().contains(dealerIdOrNull)) {
            throw new DomainException("labor-rate.dealer-not-linked", "Bu bayi distribütöre bağlı değil");
        }
        if (validFrom.isBefore(LocalDate.now(clock))) {
            throw new DomainException("labor-rate.past-date", "Geçmiş tarihli ücret girilemez");
        }
        boolean duplicate = labor.findRates(distributorId).stream()
                .anyMatch(r -> Objects.equals(r.dealerId(), dealerIdOrNull) && r.validFrom().equals(validFrom));
        if (duplicate) {
            throw new DomainException("labor-rate.duplicate", "Bu tarihte başlayan bir ücret zaten var");
        }
        LaborRate rate = LaborRate.create(distributorId, dealerIdOrNull, hourlyRate, validFrom);
        labor.save(rate);
        return rate;
    }

    /**
     * İşçilik fiyatı: modelin standart süresi × bayi için o tarihte geçerli saat ücreti.
     * Bayi kullanıcısı her zaman kendi ücretini görür (başka bayi ID'si gönderse bile).
     */
    @Transactional(readOnly = true)
    public LaborQuote quote(CatalogScope scope, UUID operationId, UUID modelId, UUID dealerIdOrNull, LocalDate dateOrNull) {
        LaborOperation op = operation(operationId);
        scope.requireCanRead(op.distributorId());
        refs.requireModelsOf(op.distributorId(), List.of(modelId));
        VehicleModel model = refs.model(modelId);
        UUID dealerId = scope.organizationType() == OrganizationType.DEALER ? scope.organizationId() : dealerIdOrNull;
        LocalDate date = dateOrNull == null ? LocalDate.now(clock) : dateOrNull;
        LaborRate rate = LaborRate.effective(labor.findRates(op.distributorId()), dealerId, date)
                .orElseThrow(() -> new DomainException("labor-rate.not-defined", "Bu tarih için tanımlı saat ücreti yok"));
        BigDecimal hours = op.hoursFor(modelId);
        return new LaborQuote(op, ModelRef.of(model), hours, rate, rate.hourlyRate().times(hours));
    }

    private LaborOperation operation(UUID id) {
        return labor.findOperation(id).orElseThrow(() -> new NotFoundException("labor-operation", id));
    }
}
