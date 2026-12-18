package com.motobayi.inventory.application;

import com.motobayi.catalog.api.PartSummary;
import com.motobayi.inventory.domain.StockMovement;
import com.motobayi.inventory.domain.Transfer;
import com.motobayi.inventory.domain.Warehouse;
import com.motobayi.shared.domain.Money;

/** Ekranlara dönen okuma modelleri. Maliyet alanları, görme yetkisi olmayana null döner. */
public final class InventoryViews {

    public record WarehouseView(Warehouse warehouse, String organizationName) {
    }

    public record StockRowView(PartSummary part, int onHand, int reserved, int available, Money value,
                               Integer minimum, Integer organizationTotal, boolean belowMinimum) {
    }

    public record CriticalRowView(PartSummary part, int minimum, int onHand, int shortage) {
    }

    public record MovementView(StockMovement movement, boolean costVisible) {
    }

    public record TransferView(Transfer transfer, String fromOrganizationName, String toOrganizationName,
                               java.util.Map<java.util.UUID, PartSummary> parts) {
    }

    private InventoryViews() {
    }
}
