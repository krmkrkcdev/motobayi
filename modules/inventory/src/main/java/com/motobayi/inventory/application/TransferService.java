package com.motobayi.inventory.application;

import com.motobayi.catalog.api.PartCatalog;
import com.motobayi.catalog.api.PartSummary;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.inventory.application.InventoryViews.TransferView;
import com.motobayi.inventory.application.StockEngine.Ref;
import com.motobayi.inventory.application.port.StockStore.Key;
import com.motobayi.inventory.application.port.TransferEventPublisher;
import com.motobayi.inventory.application.port.TransferRepository;
import com.motobayi.inventory.domain.CostLayer;
import com.motobayi.inventory.domain.InventoryScope;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.inventory.domain.Transfer;
import com.motobayi.inventory.domain.TransferLine;
import com.motobayi.inventory.domain.Warehouse;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Depolar arası transfer.
 * <ul>
 *   <li>Aynı organizasyon: tek adımda çıkış + giriş, maliyet lotlarla taşınır.</li>
 *   <li>Organizasyonlar arası: sevkte çıkış (mal yolda), alıcı teslim alınca satır fiyatıyla giriş.
 *       Bu bir satış olduğu için {@code INVENTORY_TRANSFERS:APPROVE} yetkisi ister.</li>
 *   <li>Her parça için iki taraf da o parçanın distribütörünün ağında olmalı (distribütörün kendisi ya da bağlı bayisi).</li>
 * </ul>
 */
@Service
public class TransferService {

    public record LineRequest(UUID partId, int quantity, Money unitPriceOrNull) {
    }

    private final TransferRepository transfers;
    private final WarehouseService warehouses;
    private final StockEngine engine;
    private final PartCatalog parts;
    private final OrganizationDirectory organizations;
    private final TransferEventPublisher events;
    private final Clock clock;

    public TransferService(TransferRepository transfers, WarehouseService warehouses, StockEngine engine, PartCatalog parts,
                           OrganizationDirectory organizations, TransferEventPublisher events, Clock clock) {
        this.transfers = transfers;
        this.warehouses = warehouses;
        this.engine = engine;
        this.parts = parts;
        this.organizations = organizations;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public TransferView create(InventoryScope scope, boolean canApprove, UUID fromWarehouseId, UUID toWarehouseId,
                               List<LineRequest> requests, String note, UUID userId) {
        Warehouse from = warehouses.get(fromWarehouseId);
        Warehouse to = warehouses.get(toWarehouseId);
        scope.requireOwner(from.organizationId());
        boolean interOrg = !from.organizationId().equals(to.organizationId());
        if (interOrg && !canApprove) {
            throw new ForbiddenException("transfer.approval-required",
                    "Başka bir organizasyona sevkiyat satış sayılır; transfer onay yetkisi gerekir");
        }
        Map<UUID, PartSummary> info = parts.findAll(requests.stream().map(LineRequest::partId).toList());
        List<TransferLine> lines = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            LineRequest r = requests.get(i);
            PartSummary part = info.get(r.partId());
            if (part == null) {
                throw new NotFoundException("part", r.partId());
            }
            if (interOrg) {
                requireInNetwork(part, from.organizationId(), to.organizationId());
            }
            Money price = interOrg ? (r.unitPriceOrNull() != null ? r.unitPriceOrNull() : part.listPrice()) : null;
            lines.add(new TransferLine(i + 1, r.partId(), r.quantity(), price, null));
        }
        String number = "TR-%d-%06d".formatted(Year.now(clock).getValue(), transfers.nextNumber());
        Transfer transfer = Transfer.create(number, from, to, lines, blankToNull(note), userId, clock.instant());

        // Kilitler tek seferde ve sıralı alınır: aynı anda ters yönde iki transfer kilitlenip birbirini beklemesin.
        Set<Key> keys = new HashSet<>();
        lines.forEach(l -> keys.add(new Key(from.id(), l.partId())));
        if (!interOrg) {
            lines.forEach(l -> keys.add(new Key(to.id(), l.partId())));
        }
        Map<Key, StockBalance> balances = engine.lock(keys);
        Ref ref = new Ref("TRANSFER", transfer.id(), number, userId);
        List<TransferLine> shipped = new ArrayList<>();
        for (TransferLine line : lines) {
            List<CostLayer> layers = engine.issue(balances.get(new Key(from.id(), line.partId())), line.quantity(), false,
                    MovementType.TRANSFER_OUT, ref);
            shipped.add(line.withLayers(layers));
            if (!interOrg) {
                engine.receiveLayers(balances.get(new Key(to.id(), line.partId())), layers, MovementType.TRANSFER_IN, ref);
            }
        }
        transfer.recordConsumedLayers(shipped);
        transfers.insert(transfer);
        return view(transfer);
    }

    /** Alıcı teslim alır: mal, satır fiyatı maliyetiyle yeni lot olarak alıcı depoya girer; "teslim alındı" olayı yayınlanır. */
    @Transactional
    public TransferView receive(InventoryScope scope, UUID transferId, UUID userId) {
        Transfer transfer = transfers.findByIdForUpdate(transferId).orElseThrow(() -> new NotFoundException("transfer", transferId));
        transfer.receive(scope.organizationId(), userId, clock.instant());
        UUID to = transfer.to().id();
        Map<Key, StockBalance> balances = engine.lock(transfer.lines().stream().map(l -> new Key(to, l.partId())).toList());
        Ref ref = new Ref("TRANSFER", transfer.id(), transfer.number(), userId);
        for (TransferLine line : transfer.lines()) {
            engine.receive(balances.get(new Key(to, line.partId())), line.quantity(), line.unitPrice(), MovementType.TRANSFER_IN, ref);
        }
        transfers.updateStatus(transfer);
        // Satış gerçekleşti: olay aynı transaction'da outbox'a yazılır, muhasebe gönderen için fatura taslağı hazırlar.
        events.received(transfer, parts.findAll(transfer.lines().stream().map(TransferLine::partId).toList()));
        return view(transfers.findById(transferId).orElseThrow());
    }

    /** Gönderen, teslimden önce iptal eder: mal, çıkıştaki FIFO maliyetleriyle gönderen depoya geri girer. */
    @Transactional
    public TransferView cancel(InventoryScope scope, UUID transferId, UUID userId) {
        Transfer transfer = transfers.findByIdForUpdate(transferId).orElseThrow(() -> new NotFoundException("transfer", transferId));
        transfer.cancel(scope.organizationId(), userId, clock.instant());
        UUID from = transfer.from().id();
        Map<Key, StockBalance> balances = engine.lock(transfer.lines().stream().map(l -> new Key(from, l.partId())).toList());
        Ref ref = new Ref("TRANSFER", transfer.id(), transfer.number(), userId);
        for (TransferLine line : transfer.lines()) {
            engine.receiveLayers(balances.get(new Key(from, line.partId())), line.layers(), MovementType.TRANSFER_RETURN, ref);
        }
        transfers.updateStatus(transfer);
        return view(transfers.findById(transferId).orElseThrow());
    }

    @Transactional(readOnly = true)
    public TransferView get(InventoryScope scope, UUID transferId) {
        Transfer transfer = transfers.findById(transferId).orElseThrow(() -> new NotFoundException("transfer", transferId));
        if (!isParty(scope, transfer)) {
            throw new ForbiddenException("transfer.not-visible", "Bu transferi göremezsiniz");
        }
        return view(transfer);
    }

    /** Kullanıcının organizasyonunun gönderen ya da alıcı olduğu transferler (platform: hepsi). */
    @Transactional(readOnly = true)
    public PageResult<TransferView> list(InventoryScope scope, PageQuery page) {
        Set<UUID> orgs = scope.organizationType() == OrganizationType.PLATFORM ? null : Set.of(scope.organizationId());
        PageResult<Transfer> result = transfers.page(orgs, page);
        Set<UUID> orgIds = result.content().stream()
                .flatMap(t -> java.util.stream.Stream.of(t.from().organizationId(), t.to().organizationId()))
                .collect(Collectors.toSet());
        Map<UUID, String> names = organizations.findAll(orgIds).stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
        Map<UUID, PartSummary> partInfo = parts.findAll(result.content().stream()
                .flatMap(t -> t.lines().stream().map(TransferLine::partId)).collect(Collectors.toSet()));
        return result.map(t -> new TransferView(t, names.get(t.from().organizationId()), names.get(t.to().organizationId()), partInfo));
    }

    private void requireInNetwork(PartSummary part, UUID... organizations) {
        for (UUID org : organizations) {
            boolean inNetwork = org.equals(part.distributorId()) || this.organizations.distributorsOf(org).contains(part.distributorId());
            if (!inNetwork) {
                throw new DomainException("transfer.outside-network",
                        "%s parçası için iki taraf da aynı distribütörle çalışmalı".formatted(part.code()));
            }
        }
    }

    private boolean isParty(InventoryScope scope, Transfer t) {
        return scope.organizationType() == OrganizationType.PLATFORM
                || t.from().organizationId().equals(scope.organizationId())
                || t.to().organizationId().equals(scope.organizationId());
    }

    private TransferView view(Transfer t) {
        Map<UUID, String> names = organizations.findAll(List.of(t.from().organizationId(), t.to().organizationId()))
                .stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
        return new TransferView(t, names.get(t.from().organizationId()), names.get(t.to().organizationId()),
                parts.findAll(t.lines().stream().map(TransferLine::partId).toList()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
