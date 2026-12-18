package com.motobayi.service.application;

import com.motobayi.catalog.api.ServiceCatalog.ModelSummary;
import com.motobayi.service.domain.Customer;
import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.WorkOrder;

/** Ekranlara dönen okuma modelleri. */
public final class ServiceViews {

    public record VehicleView(Vehicle vehicle, ModelSummary model) {
    }

    /**
     * @param customer      distribütör ve başka bayi için null (kişisel veri)
     * @param privateVisible parça maliyeti gibi bayiye özel bilgiler gösterilsin mi
     */
    public record WorkOrderView(WorkOrder workOrder, VehicleView vehicle, Customer customer, String dealerName,
                                boolean privateVisible) {
    }

    private ServiceViews() {
    }
}
