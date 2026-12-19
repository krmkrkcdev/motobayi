package com.motobayi.service.adapter.out.messaging;

import com.motobayi.platform.messaging.MessagingConfig;
import com.motobayi.platform.messaging.Outbox;
import com.motobayi.service.api.WorkOrderEvents;
import com.motobayi.service.application.port.WorkOrderEventPublisher;
import com.motobayi.service.domain.Vehicle;
import com.motobayi.service.domain.WorkOrder;
import com.motobayi.service.domain.WorkOrderLine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

@Component
class OutboxWorkOrderEventPublisher implements WorkOrderEventPublisher {

    private final Outbox outbox;

    OutboxWorkOrderEventPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    @Override
    public void completed(WorkOrder wo, Vehicle vehicle) {
        var event = new WorkOrderEvents.Completed(1, wo.id(), wo.number(), wo.dealerId(), wo.distributorId(), wo.customerId(),
                vehicle.id(), vehicle.vin(), vehicle.modelId(), vehicle.warrantyStart(), wo.km(), wo.complaint(), wo.diagnosis(),
                wo.closedAt(), wo.lines().stream().map(OutboxWorkOrderEventPublisher::line).toList());
        // Anahtar iş emri id'si: aynı iş emrinin olayları sırayla işlenir.
        outbox.publish(WorkOrderEvents.COMPLETED_TOPIC, wo.id().toString(), WorkOrderEvents.COMPLETED_TYPE, event);
    }

    private static WorkOrderEvents.Line line(WorkOrderLine l) {
        return new WorkOrderEvents.Line(l.id(), l.type().name(), l.itemId(), l.code(), l.name(), l.quantity(),
                l.unitPrice().amount(), l.vatRate(), l.payer().name(), l.partGroupId(), l.cost() == null ? null : l.cost().amount());
    }

    @Configuration
    static class Topics {
        @Bean
        KafkaAdmin.NewTopics serviceTopics() {
            return MessagingConfig.topicsWithDeadLetter(WorkOrderEvents.COMPLETED_TOPIC);
        }
    }
}
