package com.motobayi.service.adapter.in.web;

import com.motobayi.catalog.api.ServiceCatalog.ModelSummary;
import com.motobayi.service.application.ServiceViews.VehicleView;
import com.motobayi.service.application.ServiceViews.WorkOrderView;
import com.motobayi.service.application.port.WorkOrderRepository.Summary;
import com.motobayi.service.domain.Customer;
import com.motobayi.service.domain.Payer;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import com.motobayi.service.domain.WorkOrderStatus;
import com.motobayi.service.domain.WorkOrderTotals;
import com.motobayi.shared.domain.Money;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

final class Dtos {

    record ModelDto(UUID id, UUID distributorId, String brandName, String code, String name) {
        static ModelDto of(ModelSummary m) {
            return new ModelDto(m.id(), m.distributorId(), m.brandName(), m.code(), m.name());
        }
    }

    record VehicleDto(UUID id, String vin, String plate, ModelDto model, LocalDate warrantyStart, int lastKm, long version) {
        static VehicleDto of(VehicleView v) {
            var x = v.vehicle();
            return new VehicleDto(x.id(), x.vin(), x.plate(), ModelDto.of(v.model()), x.warrantyStart(), x.lastKm(), x.version());
        }
    }

    record RegisterVehicleRequest(@NotBlank String vin, @NotNull UUID modelId, @Size(max = 12) String plate,
                                  @NotNull LocalDate warrantyStart, @Min(0) int km) {
    }

    record CustomerDto(UUID id, String fullName, String phone, String email, long version) {
        static CustomerDto of(Customer c) {
            return c == null ? null : new CustomerDto(c.id(), c.fullName(), c.phone(), c.email(), c.version());
        }
    }

    record CustomerRequest(@NotBlank @Size(max = 150) String fullName, @NotBlank String phone,
                           @Size(max = 200) String email, Long version) {
    }

    record OpenWorkOrderRequest(@NotNull UUID vehicleId, @NotNull UUID customerId, @NotNull UUID warehouseId,
                                @Min(0) int km, @NotBlank @Size(max = 1000) String complaint) {
    }

    record LaborLineRequest(@NotNull Long version, @NotNull UUID operationId, @NotNull Payer payer) {
    }

    record PartLineRequest(@NotNull Long version, @NotNull UUID partId, @Min(1) @Max(999) int quantity, @NotNull Payer payer) {
    }

    record ActionRequest(@NotNull Long version, @Size(max = 2000) String text) {
    }

    /** {@code cost}: FIFO maliyeti, yalnızca bayiye. {@code reserved}: parça stokta ayrıldı mı. */
    record LineDto(UUID id, WorkOrderLine.Type type, UUID itemId, String code, String name, BigDecimal quantity,
                   BigDecimal unitPrice, BigDecimal vatRate, Payer payer, BigDecimal net, BigDecimal vat,
                   Boolean reserved, BigDecimal cost) {
        static LineDto of(WorkOrderLine l, boolean privateVisible) {
            return new LineDto(l.id(), l.type(), l.itemId(), l.code(), l.name(), l.quantity(), l.unitPrice().amount(),
                    l.vatRate(), l.payer(), l.net().amount(), l.vat().amount(),
                    l.type() == WorkOrderLine.Type.PART ? l.reservationId() != null : null,
                    privateVisible && l.cost() != null ? l.cost().amount() : null);
        }
    }

    record AmountsDto(BigDecimal labor, BigDecimal parts, BigDecimal vat, BigDecimal gross) {
        static AmountsDto of(WorkOrderTotals.Amounts a) {
            return new AmountsDto(a.labor().amount(), a.parts().amount(), a.vat().amount(), a.gross().amount());
        }
    }

    record WorkOrderDto(UUID id, String number, WorkOrderStatus status, UUID dealerId, String dealerName, UUID warehouseId,
                        VehicleDto vehicle, CustomerDto customer, int km, String complaint, String diagnosis,
                        String customerApprovedBy, Instant customerApprovedAt, String cancelReason,
                        Instant createdAt, Instant closedAt, List<LineDto> lines, Map<Payer, AmountsDto> totalsByPayer,
                        AmountsDto total, BigDecimal partsCost, long version) {
        static WorkOrderDto of(WorkOrderView v) {
            WorkOrder w = v.workOrder();
            WorkOrderTotals t = w.totals();
            Map<Payer, AmountsDto> byPayer = new TreeMap<>();
            t.byPayer().forEach((p, a) -> byPayer.put(p, AmountsDto.of(a)));
            return new WorkOrderDto(w.id(), w.number(), w.status(), w.dealerId(), v.dealerName(), w.warehouseId(),
                    VehicleDto.of(v.vehicle()), CustomerDto.of(v.customer()), w.km(), w.complaint(), w.diagnosis(),
                    w.customerApprovedBy(), w.customerApprovedAt(), w.cancelReason(), w.createdAt(), w.closedAt(),
                    w.lines().stream().map(l -> LineDto.of(l, v.privateVisible())).toList(), byPayer, AmountsDto.of(t.total()),
                    v.privateVisible() ? w.partsCost().map(Money::amount).orElse(null) : null, w.version());
        }
    }

    record WorkOrderSummaryDto(UUID id, String number, WorkOrderStatus status, UUID dealerId, String dealerName, String vin,
                               String plate, UUID modelId, String customerName, int km, BigDecimal grossTotal, Instant createdAt) {
        static WorkOrderSummaryDto of(Summary s) {
            return new WorkOrderSummaryDto(s.id(), s.number(), s.status(), s.dealerId(), s.dealerName(), s.vin(), s.plate(), s.modelId(),
                    s.customerName(), s.km(), s.grossTotal().amount(), s.createdAt());
        }
    }

    private Dtos() {
    }
}
