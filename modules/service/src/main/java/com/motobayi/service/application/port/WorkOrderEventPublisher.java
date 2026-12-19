package com.motobayi.service.application.port;

import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.WorkOrder;

/** İş emri olaylarının çıkış kapısı. Uygulama katmanı olayın nasıl taşındığını (outbox, Kafka) bilmez. */
public interface WorkOrderEventPublisher {

    void completed(WorkOrder workOrder, Vehicle vehicle);
}
