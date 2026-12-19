package com.motobayi.warranty.application;

import com.motobayi.catalog.api.ServiceCatalog;
import com.motobayi.catalog.api.ServiceCatalog.WarrantyCoverage;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.service.api.WorkOrderEvents;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import com.motobayi.warranty.application.port.WarrantyClaimRepository;
import com.motobayi.warranty.application.port.WarrantyClaimRepository.Summary;
import com.motobayi.warranty.application.port.WarrantyEventPublisher;
import com.motobayi.warranty.domain.ClaimLine;
import com.motobayi.warranty.domain.ClaimStatus;
import com.motobayi.warranty.domain.Coverage;
import com.motobayi.warranty.domain.LineDecisionInput;
import com.motobayi.warranty.domain.WarrantyClaim;
import com.motobayi.warranty.domain.WarrantyScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WarrantyClaimService {

    private static final Logger log = LoggerFactory.getLogger(WarrantyClaimService.class);

    private final WarrantyClaimRepository claims;
    private final ServiceCatalog catalog;
    private final OrganizationDirectory organizations;
    private final WarrantyEventPublisher events;
    private final Clock clock;

    public WarrantyClaimService(WarrantyClaimRepository claims, ServiceCatalog catalog, OrganizationDirectory organizations,
                                WarrantyEventPublisher events, Clock clock) {
        this.claims = claims;
        this.catalog = catalog;
        this.organizations = organizations;
        this.events = events;
        this.clock = clock;
    }

    /** Başvuru ekranının ihtiyaç duyduğu her şey: başvuru, kurum ve model adları, süresi dolmuş mu. */
    public record ClaimView(WarrantyClaim claim, String dealerName, String distributorName, String modelName, boolean expired) {
    }

    /** Bir satırın kararı (REST'ten gelir). */
    public record LineDecision(UUID lineId, ClaimLine.Decision decision, java.math.BigDecimal approvedAmount, String note) {
    }

    // --- olaydan taslak ---

    /**
     * Tamamlanan iş emrinden taslak başvuru. Garanti satırı yoksa ya da iş emrinin başvurusu zaten varsa bir şey yapmaz
     * (olay iki kez gelse de tek başvuru oluşur). Çağıranın transaction'ında çalışır.
     */
    @Transactional
    public Optional<WarrantyClaim> draftFrom(WorkOrderEvents.Completed e) {
        List<WorkOrderEvents.Line> warrantyLines = e.lines().stream().filter(l -> "WARRANTY".equals(l.payer())).toList();
        if (warrantyLines.isEmpty() || claims.existsForWorkOrder(e.workOrderId())) {
            return Optional.empty();
        }
        LocalDate repairDate = LocalDate.ofInstant(e.completedAt(), clock.getZone());
        int days = catalog.policy(e.distributorId()).claimSubmissionDays();
        List<ClaimLine> lines = warrantyLines.stream().map(l -> line(e, l, repairDate)).toList();
        var source = new WarrantyClaim.Source(e.workOrderId(), e.number(), e.dealerId(), e.distributorId(), e.vehicleId(), e.vin(),
                e.modelId(), e.warrantyStart(), e.km(), e.complaint(), e.diagnosis(), e.completedAt());
        String number = "GB-%d-%06d".formatted(repairDate.getYear(), claims.nextNumber());
        WarrantyClaim claim = claims.save(WarrantyClaim.draft(number, source, lines, repairDate.plusDays(days), clock.instant()));
        log.info("Garanti başvurusu taslağı oluştu: {} ({} satır, iş emri {})", claim.number(), lines.size(), e.number());
        return Optional.of(claim);
    }

    /** Satırın garanti kuralına göre o günkü durumu hesaplanıp başvuruya kopyalanır; distribütör karar verirken görür. */
    private ClaimLine line(WorkOrderEvents.Completed e, WorkOrderEvents.Line l, LocalDate repairDate) {
        WarrantyCoverage c = catalog.warranty(e.modelId(), l.partGroupId(), e.warrantyStart(), repairDate, e.km());
        return new ClaimLine(UUID.randomUUID(), l.lineId(), ClaimLine.Type.valueOf(l.type()), l.code(), l.name(), l.quantity(),
                Money.of(l.unitPrice(), Money.TRY), l.vatRate(), l.partGroupId(),
                new Coverage(c.covered(), c.reason(), c.expiresOn(), c.maxKm()), null, null, null);
    }

    // --- sorgular ---

    @Transactional(readOnly = true)
    public PageResult<Summary> list(WarrantyScope scope, Collection<ClaimStatus> statuses, String text, UUID workOrderIdOrNull,
                                    PageQuery page) {
        var query = switch (scope.organizationType()) {
            case DEALER -> new WarrantyClaimRepository.Query(Set.of(scope.organizationId()), null, statuses, text, workOrderIdOrNull);
            case DISTRIBUTOR -> new WarrantyClaimRepository.Query(scope.linkedOrganizationIds(), scope.organizationId(), statuses, text,
                    workOrderIdOrNull);
            case PLATFORM -> new WarrantyClaimRepository.Query(null, null, statuses, text, workOrderIdOrNull);
        };
        PageResult<Summary> result = claims.search(query, page);
        Map<UUID, String> names = names(result.content().stream().map(Summary::dealerId).distinct().toList());
        return result.map(s -> s.withDealerName(names.get(s.dealerId())));
    }

    @Transactional(readOnly = true)
    public ClaimView get(WarrantyScope scope, UUID id) {
        WarrantyClaim c = load(id);
        scope.requireCanView(c);
        return view(c);
    }

    // --- bayi ---

    @Transactional
    public ClaimView submit(WarrantyScope scope, UUID userId, String userName, UUID id, long version, String note) {
        WarrantyClaim c = loadForUpdate(id, version);
        scope.requireDealerOwner(c);
        c.submit(userId, userName, note, LocalDate.now(clock), clock.instant());
        return view(claims.save(c));
    }

    @Transactional
    public ClaimView respond(WarrantyScope scope, UUID userId, String userName, UUID id, long version, String answer) {
        WarrantyClaim c = loadForUpdate(id, version);
        scope.requireDealerOwner(c);
        c.respond(userId, userName, answer, clock.instant());
        return view(claims.save(c));
    }

    // --- distribütör ---

    @Transactional
    public ClaimView requestInfo(WarrantyScope scope, UUID userId, String userName, UUID id, long version, String question) {
        WarrantyClaim c = loadForUpdate(id, version);
        scope.requireCanView(c);
        scope.requireDistributor(c);
        c.requestInfo(userId, userName, question, clock.instant());
        return view(claims.save(c));
    }

    /** Karar ve "karar verildi" olayı aynı transaction'da: olay outbox'a yazılır, muhasebe (6. aşama) dinler. */
    @Transactional
    public ClaimView decide(WarrantyScope scope, UUID userId, String userName, UUID id, long version, List<LineDecision> decisions,
                            String note) {
        WarrantyClaim c = loadForUpdate(id, version);
        scope.requireCanView(c);
        scope.requireDistributor(c);
        Map<UUID, LineDecisionInput> byLine = decisions.stream().collect(Collectors.toMap(LineDecision::lineId,
                d -> new LineDecisionInput(d.decision(), d.approvedAmount(), d.note()), (a, b) -> {
                    throw new DomainException("claim.decision-incomplete", "Her satır için tek bir karar verilmeli");
                }));
        c.decide(byLine, userId, userName, note, clock.instant());
        WarrantyClaim saved = claims.save(c);
        events.decided(saved);
        return view(saved);
    }

    // --- yardımcılar ---

    private WarrantyClaim load(UUID id) {
        return claims.findById(id).orElseThrow(() -> new NotFoundException("Garanti başvurusu", id));
    }

    private WarrantyClaim loadForUpdate(UUID id, long version) {
        WarrantyClaim c = load(id);
        if (c.version() != version) {
            throw new ConcurrencyConflictException("Garanti başvurusu", c.number());
        }
        return c;
    }

    private ClaimView view(WarrantyClaim c) {
        Map<UUID, String> names = names(List.of(c.dealerId(), c.distributorId()));
        String model = catalog.model(c.modelId()).map(ServiceCatalog.ModelSummary::name).orElse(null);
        return new ClaimView(c, names.get(c.dealerId()), names.get(c.distributorId()), model, c.expired(LocalDate.now(clock)));
    }

    private Map<UUID, String> names(Collection<UUID> ids) {
        return organizations.findAll(ids).stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
    }
}
