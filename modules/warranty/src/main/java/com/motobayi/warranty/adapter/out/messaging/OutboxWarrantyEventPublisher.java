package com.motobayi.warranty.adapter.out.messaging;

import com.motobayi.platform.messaging.MessagingConfig;
import com.motobayi.platform.messaging.Outbox;
import com.motobayi.warranty.api.WarrantyEvents;
import com.motobayi.warranty.application.port.WarrantyEventPublisher;
import com.motobayi.warranty.domain.WarrantyClaim;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

@Component
class OutboxWarrantyEventPublisher implements WarrantyEventPublisher {

    private final Outbox outbox;

    OutboxWarrantyEventPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    @Override
    public void decided(WarrantyClaim c) {
        var event = new WarrantyEvents.Decided(1, c.id(), c.number(), c.workOrderId(), c.workOrderNumber(), c.dealerId(),
                c.distributorId(), c.status().name(), c.decidedAt(), c.approvedNet().amount(), c.approvedVat().amount(),
                c.lines().stream().map(l -> new WarrantyEvents.Line(l.id(), l.workOrderLineId(), l.type().name(), l.code(), l.name(),
                        l.decision().name(), l.claimedNet().amount(), l.approvedNet().amount(), l.vatRate())).toList());
        outbox.publish(WarrantyEvents.DECIDED_TOPIC, c.id().toString(), WarrantyEvents.DECIDED_TYPE, event);
    }

    @Configuration
    static class Topics {
        @Bean
        KafkaAdmin.NewTopics warrantyTopics() {
            return MessagingConfig.topicsWithDeadLetter(WarrantyEvents.DECIDED_TOPIC);
        }
    }
}
