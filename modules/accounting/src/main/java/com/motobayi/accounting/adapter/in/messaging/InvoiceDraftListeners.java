package com.motobayi.accounting.adapter.in.messaging;

import com.motobayi.accounting.application.InvoiceDrafts;
import com.motobayi.inventory.api.TransferEvents;
import com.motobayi.platform.messaging.EventHeaders;
import com.motobayi.platform.messaging.ProcessedEvents;
import com.motobayi.service.api.WorkOrderEvents;
import com.motobayi.warranty.api.WarrantyEvents;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * Fatura taslağı doğuran üç olayın dinleyicisi. Her biri ayrı tüketici grubudur (ayrı "işlendi" kaydı, ayrı offset):
 * garanti modülü de "iş emri tamamlandı" olayını dinler; muhasebe kendi grubuyla aynı olayı bağımsız okur, biri
 * yavaşlarsa ya da hata verirse diğerini etkilemez.
 *
 * <p>İdempotentlik iki katmanlı: olay kimliği ({@code processed_event}) ve kaynağa göre tekil taslak.
 */
@Component
class InvoiceDraftListeners {

    static final String WORK_ORDER_CONSUMER = "accounting.work-order-invoice";
    static final String WARRANTY_CONSUMER = "accounting.warranty-invoice";
    static final String TRANSFER_CONSUMER = "accounting.transfer-invoice";

    private final InvoiceDrafts drafts;
    private final ProcessedEvents processed;
    private final JsonMapper json;

    InvoiceDraftListeners(InvoiceDrafts drafts, ProcessedEvents processed, JsonMapper json) {
        this.drafts = drafts;
        this.processed = processed;
        this.json = json;
    }

    @KafkaListener(id = WORK_ORDER_CONSUMER, topics = WorkOrderEvents.COMPLETED_TOPIC, groupId = WORK_ORDER_CONSUMER)
    @Transactional
    public void onWorkOrderCompleted(String payload, @Header(EventHeaders.EVENT_ID) String eventId) {
        if (processed.firstTime(WORK_ORDER_CONSUMER, UUID.fromString(eventId))) {
            drafts.fromWorkOrder(json.readValue(payload, WorkOrderEvents.Completed.class));
        }
    }

    @KafkaListener(id = WARRANTY_CONSUMER, topics = WarrantyEvents.DECIDED_TOPIC, groupId = WARRANTY_CONSUMER)
    @Transactional
    public void onWarrantyDecided(String payload, @Header(EventHeaders.EVENT_ID) String eventId) {
        if (processed.firstTime(WARRANTY_CONSUMER, UUID.fromString(eventId))) {
            drafts.fromWarrantyDecision(json.readValue(payload, WarrantyEvents.Decided.class));
        }
    }

    @KafkaListener(id = TRANSFER_CONSUMER, topics = TransferEvents.RECEIVED_TOPIC, groupId = TRANSFER_CONSUMER)
    @Transactional
    public void onTransferReceived(String payload, @Header(EventHeaders.EVENT_ID) String eventId) {
        if (processed.firstTime(TRANSFER_CONSUMER, UUID.fromString(eventId))) {
            drafts.fromTransfer(json.readValue(payload, TransferEvents.Received.class));
        }
    }
}
