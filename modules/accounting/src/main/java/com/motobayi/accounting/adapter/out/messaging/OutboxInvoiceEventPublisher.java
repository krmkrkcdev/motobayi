package com.motobayi.accounting.adapter.out.messaging;

import com.motobayi.accounting.api.AccountingEvents;
import com.motobayi.accounting.application.port.InvoiceEventPublisher;
import com.motobayi.accounting.domain.Invoice;
import com.motobayi.platform.messaging.MessagingConfig;
import com.motobayi.platform.messaging.Outbox;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

@Component
class OutboxInvoiceEventPublisher implements InvoiceEventPublisher {

    private final Outbox outbox;

    OutboxInvoiceEventPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    @Override
    public void issued(Invoice i) {
        var event = new AccountingEvents.InvoiceIssued(1, i.id(), i.ownerId(), i.type().name(), i.number(), i.issueDate(), i.dueDate(),
                i.counterparty().name(), i.counterparty().taxNumber(), i.source().type().name(), i.source().number(),
                i.net().amount(), i.vat().amount(), i.gross().amount(), i.issuedAt(),
                i.lines().stream().map(l -> new AccountingEvents.Line(l.code(), l.description(), l.quantity(), l.unitPrice().amount(),
                        l.vatRate(), l.net().amount(), l.vat().amount())).toList());
        // Anahtar fatura kimliği: aynı faturanın olayları aynı bölümde, sırayla.
        outbox.publish(AccountingEvents.INVOICE_ISSUED_TOPIC, i.id().toString(), AccountingEvents.INVOICE_ISSUED_TYPE, event);
    }

    @Configuration
    static class Topics {
        @Bean
        KafkaAdmin.NewTopics accountingTopics() {
            return MessagingConfig.topicsWithDeadLetter(AccountingEvents.INVOICE_ISSUED_TOPIC);
        }
    }
}
