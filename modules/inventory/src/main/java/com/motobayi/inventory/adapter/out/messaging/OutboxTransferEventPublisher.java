package com.motobayi.inventory.adapter.out.messaging;

import com.motobayi.catalog.api.PartSummary;
import com.motobayi.inventory.api.TransferEvents;
import com.motobayi.inventory.application.port.TransferEventPublisher;
import com.motobayi.inventory.domain.Transfer;
import com.motobayi.platform.messaging.MessagingConfig;
import com.motobayi.platform.messaging.Outbox;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
class OutboxTransferEventPublisher implements TransferEventPublisher {

    private final Outbox outbox;

    OutboxTransferEventPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    @Override
    public void received(Transfer t, Map<UUID, PartSummary> parts) {
        var event = new TransferEvents.Received(1, t.id(), t.number(), t.from().organizationId(), t.to().organizationId(),
                t.closedAt(), t.lines().stream().map(l -> {
                    PartSummary p = parts.get(l.partId());
                    return new TransferEvents.Line(l.partId(), p.code(), p.name(), l.quantity(), l.unitPrice().amount(), p.vatRate());
                }).toList());
        outbox.publish(TransferEvents.RECEIVED_TOPIC, t.id().toString(), TransferEvents.RECEIVED_TYPE, event);
    }

    @Configuration
    static class Topics {
        @Bean
        KafkaAdmin.NewTopics inventoryTopics() {
            return MessagingConfig.topicsWithDeadLetter(TransferEvents.RECEIVED_TOPIC);
        }
    }
}
