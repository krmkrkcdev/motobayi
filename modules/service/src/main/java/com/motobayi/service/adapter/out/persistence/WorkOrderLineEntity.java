package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.domain.Payer;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.shared.domain.Money;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "work_order_line")
class WorkOrderLineEntity {

    @Id
    private UUID id;
    private int position;
    @Enumerated(EnumType.STRING)
    private WorkOrderLine.Type type;
    private UUID itemId;
    private String code;
    private String name;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal vatRate;
    @Enumerated(EnumType.STRING)
    private Payer payer;
    private UUID partGroupId;
    private UUID reservationId;
    private BigDecimal cost;

    protected WorkOrderLineEntity() {
    }

    static WorkOrderLineEntity newFrom(WorkOrderLine l, int position) {
        WorkOrderLineEntity e = new WorkOrderLineEntity();
        e.id = l.id();
        e.type = l.type();
        e.itemId = l.itemId();
        e.code = l.code();
        e.name = l.name();
        e.quantity = l.quantity();
        e.unitPrice = l.unitPrice().amount();
        e.vatRate = l.vatRate();
        e.payer = l.payer();
        e.partGroupId = l.partGroupId();
        e.apply(l, position);
        return e;
    }

    /** Satır eklendikten sonra yalnızca sırası, rezervasyonu ve maliyeti değişir. */
    void apply(WorkOrderLine l, int position) {
        this.position = position;
        reservationId = l.reservationId();
        cost = l.cost() == null ? null : l.cost().amount();
    }

    UUID id() {
        return id;
    }

    WorkOrderLine toDomain() {
        return new WorkOrderLine(id, type, itemId, code, name, quantity, Money.of(unitPrice, Money.TRY), vatRate, payer,
                partGroupId, reservationId, cost == null ? null : Money.of(cost, Money.TRY));
    }
}
