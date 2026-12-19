package com.motobayi.platform.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

/**
 * Idempotent tüketici: olayı işlemeden önce "işlendi" kaydı eklenir. Kayıt zaten varsa olay daha önce işlenmiştir.
 * Kayıt işin kendisiyle aynı transaction'dadır: iş geri alınırsa kayıt da geri alınır ve olay yeniden denenebilir.
 */
@Component
public class ProcessedEvents {

    private final JdbcClient jdbc;
    private final Clock clock;

    ProcessedEvents(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** @return olay bu tüketici için ilk kez geldiyse true; daha önce işlendiyse false (tekrar, atlanmalı) */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean firstTime(String consumer, UUID eventId) {
        return jdbc.sql("""
                        insert into processed_event (consumer, event_id, processed_at) values (:consumer, :id, :at)
                        on conflict do nothing""")
                .param("consumer", consumer).param("id", eventId).param("at", Timestamp.from(clock.instant()))
                .update() == 1;
    }
}
