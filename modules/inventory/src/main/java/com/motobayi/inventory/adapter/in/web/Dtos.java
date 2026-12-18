package com.motobayi.inventory.adapter.in.web;

import com.motobayi.catalog.api.PartSummary;
import com.motobayi.inventory.application.InventoryViews.CriticalRowView;
import com.motobayi.inventory.application.InventoryViews.MovementView;
import com.motobayi.inventory.application.InventoryViews.StockRowView;
import com.motobayi.inventory.application.InventoryViews.TransferView;
import com.motobayi.inventory.application.InventoryViews.WarehouseView;
import com.motobayi.inventory.domain.CostLayer;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.TransferLine;
import com.motobayi.inventory.domain.TransferStatus;
import com.motobayi.shared.domain.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class Dtos {

    record WarehouseDto(UUID id, UUID organizationId, String organizationName, String code, String name, boolean central, boolean active) {
        static WarehouseDto of(WarehouseView v) {
            var w = v.warehouse();
            return new WarehouseDto(w.id(), w.organizationId(), v.organizationName(), w.code(), w.name(), w.central(), w.active());
        }
    }

    record CreateWarehouseRequest(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 100) String name) {
    }

    record PartRef(UUID id, String code, String name, String unit, BigDecimal listPrice) {
        static PartRef of(PartSummary p) {
            return p == null ? null : new PartRef(p.id(), p.code(), p.name(), p.unit(), p.listPrice().amount());
        }
    }

    /** {@code value}: açık FIFO lotlarının değeri; maliyeti görme yetkisi yoksa null. */
    record StockRowDto(PartRef part, int onHand, int reserved, int available, BigDecimal value,
                       Integer minimum, Integer organizationTotal, boolean belowMinimum) {
        static StockRowDto of(StockRowView v) {
            return new StockRowDto(PartRef.of(v.part()), v.onHand(), v.reserved(), v.available(), amount(v.value()),
                    v.minimum(), v.organizationTotal(), v.belowMinimum());
        }
    }

    record CriticalRowDto(PartRef part, int minimum, int onHand, int shortage) {
        static CriticalRowDto of(CriticalRowView v) {
            return new CriticalRowDto(PartRef.of(v.part()), v.minimum(), v.onHand(), v.shortage());
        }
    }

    record MovementDto(UUID id, UUID partId, MovementType type, int quantity, BigDecimal totalCost, Instant occurredAt,
                       String referenceType, UUID referenceId, String referenceNo) {
        static MovementDto of(MovementView v) {
            var m = v.movement();
            return new MovementDto(m.id(), m.partId(), m.type(), m.quantity(), v.costVisible() ? m.totalCost().amount() : null,
                    m.occurredAt(), m.referenceType(), m.referenceId(), m.referenceNo());
        }
    }

    record ReceiptLineRequest(@NotNull UUID partId, @Min(1) int quantity, @NotNull @DecimalMin("0") BigDecimal unitCost) {
    }

    record ReceiptRequest(@NotNull UUID warehouseId, @Size(max = 40) String documentNo,
                          @NotEmpty @Size(max = 200) List<@Valid ReceiptLineRequest> lines) {
    }

    record MinimumStockRequest(@NotNull UUID dealerId, @NotNull UUID partId, @Min(0) int quantity) {
    }

    record TransferLineRequest(@NotNull UUID partId, @Min(1) int quantity, @DecimalMin("0") BigDecimal unitPrice) {
    }

    record TransferRequest(@NotNull UUID fromWarehouseId, @NotNull UUID toWarehouseId, @Size(max = 500) String note,
                           @NotEmpty @Size(max = 200) List<@Valid TransferLineRequest> lines) {
    }

    record TransferLineDto(int lineNo, PartRef part, int quantity, BigDecimal unitPrice, BigDecimal cost) {
    }

    /**
     * Gönderenin maliyeti ({@code cost}) yalnızca gönderene gösterilir: alıcı, satıcının ne kadar kâr ettiğini görmemeli.
     */
    record TransferDto(UUID id, String number, TransferStatus status, boolean interOrganization,
                       UUID fromWarehouseId, String fromWarehouseName, UUID fromOrganizationId, String fromOrganizationName,
                       UUID toWarehouseId, String toWarehouseName, UUID toOrganizationId, String toOrganizationName,
                       String note, Instant createdAt, Instant closedAt, BigDecimal totalPrice, long version,
                       List<TransferLineDto> lines) {
        static TransferDto of(TransferView v, UUID viewerOrganizationId, boolean platform) {
            var t = v.transfer();
            boolean seesCost = platform || t.from().organizationId().equals(viewerOrganizationId);
            List<TransferLineDto> lines = t.lines().stream().map(l -> new TransferLineDto(l.lineNo(), PartRef.of(v.parts().get(l.partId())),
                    l.quantity(), amount(l.unitPrice()),
                    seesCost && !l.layers().isEmpty() ? CostLayer.total(l.layers(), Money.zero(Money.TRY)).amount() : null)).toList();
            BigDecimal total = t.interOrganization()
                    ? t.lines().stream().map(l -> l.unitPrice().amount().multiply(BigDecimal.valueOf(l.quantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    : null;
            return new TransferDto(t.id(), t.number(), t.status(), t.interOrganization(),
                    t.from().id(), t.from().name(), t.from().organizationId(), v.fromOrganizationName(),
                    t.to().id(), t.to().name(), t.to().organizationId(), v.toOrganizationName(),
                    t.note(), t.createdAt(), t.closedAt(), total, t.version(), lines);
        }
    }

    static BigDecimal amount(Money m) {
        return m == null ? null : m.amount();
    }


    private Dtos() {
    }
}
