package com.motobayi.inventory.application;

import com.motobayi.catalog.api.PartCatalog;
import com.motobayi.catalog.api.PartSummary;
import com.motobayi.inventory.application.InventoryViews.CriticalRowView;
import com.motobayi.inventory.application.InventoryViews.MovementView;
import com.motobayi.inventory.application.InventoryViews.StockRowView;
import com.motobayi.inventory.application.StockEngine.Ref;
import com.motobayi.inventory.application.port.MinimumStockRepository;
import com.motobayi.inventory.application.port.MinimumStockRepository.MinimumStock;
import com.motobayi.inventory.application.port.StockStore;
import com.motobayi.inventory.application.port.StockStore.Key;
import com.motobayi.inventory.domain.InventoryScope;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.inventory.domain.Warehouse;
import com.motobayi.shared.domain.DomainException;
import com.motobayi.shared.domain.ForbiddenException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.OrganizationType;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Stok sorguları, mal kabul ve minimum stok. */
@Service
public class StockService {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private final StockStore store;
    private final StockEngine engine;
    private final WarehouseService warehouses;
    private final MinimumStockRepository minimums;
    private final PartCatalog parts;

    public StockService(StockStore store, StockEngine engine, WarehouseService warehouses,
                        MinimumStockRepository minimums, PartCatalog parts) {
        this.store = store;
        this.engine = engine;
        this.warehouses = warehouses;
        this.minimums = minimums;
        this.parts = parts;
    }

    /**
     * Bir deponun stoğu. Depo başına satır sayısı katalog büyüklüğüyle sınırlı (birkaç yüz), bu yüzden parça
     * adları katalogdan toplu alınır, arama ve sayfalama bellekte yapılır. Katalog tablolarıyla SQL JOIN
     * yapmıyoruz: modüller birbirinin tablosunu okumaz (ADR-0010).
     */
    @Transactional(readOnly = true)
    public PageResult<StockRowView> stock(InventoryScope scope, UUID warehouseId, String text, boolean onlyInStock, PageQuery page) {
        Warehouse wh = warehouses.get(warehouseId);
        scope.requireCanView(wh.organizationId());
        List<StockStore.StockRow> rows = store.stockOf(warehouseId);
        Map<UUID, PartSummary> partInfo = parts.findAll(rows.stream().map(StockStore.StockRow::partId).toList());
        Map<UUID, Integer> minimum = minimumsOf(wh.organizationId());
        Map<UUID, Integer> orgTotals = minimum.isEmpty() ? Map.of() : store.onHandByPart(wh.organizationId());
        boolean seesCost = scope.seesCost(wh.organizationId());
        String needle = text == null || text.isBlank() ? null : text.trim();

        List<StockRowView> filtered = rows.stream()
                .filter(r -> partInfo.containsKey(r.partId()))
                .filter(r -> scope.canSeePart(wh.organizationId(), partInfo.get(r.partId()).distributorId()))
                .filter(r -> !onlyInStock || r.onHand() > 0)
                .filter(r -> needle == null || matches(partInfo.get(r.partId()), needle))
                .map(r -> {
                    Integer min = minimum.get(r.partId());
                    Integer total = min == null ? null : orgTotals.getOrDefault(r.partId(), 0);
                    return new StockRowView(partInfo.get(r.partId()), r.onHand(), r.reserved(), r.onHand() - r.reserved(),
                            seesCost ? r.value() : null, min, total, min != null && total < min);
                })
                .sorted(Comparator.comparing(v -> v.part().code()))
                .toList();
        int from = Math.min(page.page() * page.size(), filtered.size());
        int to = Math.min(from + page.size(), filtered.size());
        return new PageResult<>(filtered.subList(from, to), page.page(), page.size(), filtered.size());
    }

    /** Kritik stok: bayinin tüm depolarındaki toplam adet, distribütörün belirlediği minimumun altında. */
    @Transactional(readOnly = true)
    public List<CriticalRowView> critical(InventoryScope scope, UUID dealerIdOrNull) {
        UUID dealerId = dealerIdOrNull != null ? dealerIdOrNull : scope.organizationId();
        scope.requireCanView(dealerId);
        List<MinimumStock> mins = minimums.findByDealer(dealerId).stream()
                .filter(m -> scope.canSeePart(dealerId, m.distributorId()))
                .toList();
        Map<UUID, Integer> totals = store.onHandByPart(dealerId);
        Map<UUID, PartSummary> info = parts.findAll(mins.stream().map(MinimumStock::partId).toList());
        return mins.stream()
                .filter(m -> totals.getOrDefault(m.partId(), 0) < m.quantity())
                .map(m -> {
                    int onHand = totals.getOrDefault(m.partId(), 0);
                    return new CriticalRowView(info.get(m.partId()), m.quantity(), onHand, m.quantity() - onHand);
                })
                .sorted(Comparator.comparing(CriticalRowView::shortage).reversed().thenComparing(c -> c.part().code()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResult<MovementView> movements(InventoryScope scope, UUID warehouseId, UUID partIdOrNull, PageQuery page) {
        Warehouse wh = warehouses.get(warehouseId);
        scope.requireCanView(wh.organizationId());
        if (!scope.seesCost(wh.organizationId())) {
            // Başkasının deposunda yalnızca kendi parçasının hareketlerine bakılabilir.
            PartSummary part = partIdOrNull == null ? null : parts.findAll(List.of(partIdOrNull)).get(partIdOrNull);
            if (part == null || !scope.canSeePart(wh.organizationId(), part.distributorId())) {
                throw new ForbiddenException("inventory.not-visible", "Bu parçanın hareketlerini göremezsiniz");
            }
        }
        boolean seesCost = scope.seesCost(wh.organizationId());
        return store.movements(warehouseId, partIdOrNull, page).map(m -> new MovementView(m, seesCost));
    }

    public record ReceiptLine(UUID partId, int quantity, Money unitCost) {
    }

    /** Distribütörün tedarikçiden mal kabulü (merkez depoya giriş). */
    @Transactional
    public void receive(InventoryScope scope, UUID warehouseId, List<ReceiptLine> lines, String documentNo, UUID userId) {
        scope.requireDistributor();
        Warehouse wh = warehouses.get(warehouseId);
        scope.requireOwner(wh.organizationId());
        if (lines.isEmpty()) {
            throw new DomainException("receipt.no-lines", "Mal kabulde en az bir satır olmalı");
        }
        Set<UUID> partIds = lines.stream().map(ReceiptLine::partId).collect(Collectors.toSet());
        if (partIds.size() != lines.size()) {
            throw new DomainException("receipt.duplicate-part", "Aynı parça birden fazla satırda olamaz");
        }
        Map<UUID, PartSummary> info = parts.findAll(partIds);
        for (UUID id : partIds) {
            PartSummary p = info.get(id);
            if (p == null || !p.distributorId().equals(scope.organizationId())) {
                throw new DomainException("receipt.invalid-part", "Yalnızca kendi kataloğunuzdaki parçaları kabul edebilirsiniz");
            }
        }
        Map<Key, StockBalance> balances = engine.lock(partIds.stream().map(id -> new Key(warehouseId, id)).toList());
        Ref ref = new Ref("RECEIPT", UUID.randomUUID(), documentNo, userId);
        for (ReceiptLine line : lines) {
            if (line.unitCost() == null || line.unitCost().isNegative()) {
                throw new DomainException("receipt.invalid-cost", "Birim maliyet negatif olamaz");
            }
            engine.receive(balances.get(new Key(warehouseId, line.partId())), line.quantity(), line.unitCost(), MovementType.RECEIPT, ref);
        }
    }

    /** Distribütör, bağlı bayisi için kendi parçasının minimum stok seviyesini belirler (0 = kaldır). */
    @Transactional
    public void setMinimum(InventoryScope scope, UUID dealerId, UUID partId, int quantity) {
        scope.requireDistributor();
        if (!scope.linkedOrganizationIds().contains(dealerId)) {
            throw new ForbiddenException("inventory.dealer-not-linked", "Bu bayi distribütörünüze bağlı değil");
        }
        PartSummary part = parts.findAll(List.of(partId)).get(partId);
        if (part == null || !part.distributorId().equals(scope.organizationId())) {
            throw new DomainException("minimum-stock.invalid-part", "Yalnızca kendi parçalarınız için minimum belirleyebilirsiniz");
        }
        if (quantity < 0) {
            throw new DomainException("minimum-stock.invalid-quantity", "Minimum adet negatif olamaz");
        }
        if (quantity == 0) {
            minimums.delete(dealerId, partId);
        } else {
            minimums.upsert(dealerId, partId, scope.organizationId(), quantity);
        }
    }

    private Map<UUID, Integer> minimumsOf(UUID organizationId) {
        return minimums.findByDealer(organizationId).stream()
                .collect(Collectors.toMap(MinimumStock::partId, MinimumStock::quantity));
    }

    private static boolean matches(PartSummary p, String needle) {
        return p.name().toLowerCase(TURKISH).contains(needle.toLowerCase(TURKISH))
                || p.code().toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
    }
}
