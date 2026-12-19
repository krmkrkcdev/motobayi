package com.motobayi.warranty.adapter.in.messaging;

import com.motobayi.platform.messaging.EventHeaders;
import com.motobayi.platform.messaging.ProcessedEvents;
import com.motobayi.service.api.WorkOrderEvents;
import com.motobayi.warranty.application.WarrantyClaimService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/**
 * "İş emri tamamlandı" olayını dinler ve garanti başvurusu taslağını oluşturur.
 *
 * <p>Kafka bir mesajı birden fazla kez teslim edebilir. "İşlendi" kaydı ve taslak aynı transaction'dadır: olay ikinci
 * kez gelirse kayıt zaten vardır ve atlanır; taslak oluşturulurken hata olursa ikisi de geri alınır ve mesaj yeniden
 * denenir. Üç denemede de olmazsa mesaj dead letter topic'ine ("-dlt") taşınır (MessagingConfig).
 */
@Component
class WorkOrderCompletedListener {

    static final String CONSUMER = "warranty.claim-drafter";

    private final WarrantyClaimService claims;
    private final ProcessedEvents processed;
    private final JsonMapper json;

    WorkOrderCompletedListener(WarrantyClaimService claims, ProcessedEvents processed, JsonMapper json) {
        this.claims = claims;
        this.processed = processed;
        this.json = json;
    }

    @KafkaListener(id = CONSUMER, topics = WorkOrderEvents.COMPLETED_TOPIC, groupId = "motobayi-warranty")
    @Transactional
    public void on(String payload, @Header(EventHeaders.EVENT_ID) String eventId) {
        if (!processed.firstTime(CONSUMER, UUID.fromString(eventId))) {
            return;
        }
        // Bilinmeyen alanlar yok sayılır (Spring Boot'un JsonMapper ayarı): yayıncı alan eklediğinde tüketici bozulmaz.
        claims.draftFrom(json.readValue(payload, WorkOrderEvents.Completed.class));
    }
}
