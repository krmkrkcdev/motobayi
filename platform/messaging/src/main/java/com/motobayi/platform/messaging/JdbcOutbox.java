package com.motobayi.platform.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;

@Component
class JdbcOutbox implements Outbox {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final Clock clock;

    JdbcOutbox(JdbcClient jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /** MANDATORY: transaction dışında çağrılırsa hata. Outbox'ın bütün anlamı, iş verisiyle aynı transaction'da olmaktır. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID publish(String topic, String key, String eventType, Object payload) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        insert into outbox_event (id, topic, message_key, event_type, payload, created_at)
                        values (:id, :topic, :key, :type, cast(:payload as jsonb), :at)""")
                .param("id", id).param("topic", topic).param("key", key).param("type", eventType)
                .param("payload", json.writeValueAsString(payload)).param("at", Timestamp.from(clock.instant()))
                .update();
        return id;
    }
}
