package com.motobayi.platform.messaging;

import com.motobayi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Aşama 8: eski yayınlanmış olaylar ve işlenmiş olay kayıtları silinir; yayınlanmamış olaya dokunulmaz. */
@IntegrationTest
class MessagingRetentionIT {

    @Autowired
    MessagingRetention retention;

    @Autowired
    JdbcClient jdbc;

    @Test
    void oldPublishedEventsAndOldProcessedMarkersAreDeletedOthersKept() {
        Instant now = Instant.now();
        UUID oldPublished = outbox(now.minus(Duration.ofDays(10)), now.minus(Duration.ofDays(10)));
        UUID recentPublished = outbox(now.minus(Duration.ofDays(2)), now.minus(Duration.ofDays(2)));
        UUID oldUnpublished = outbox(now.minus(Duration.ofDays(40)), null);
        UUID oldProcessed = processed(now.minus(Duration.ofDays(31)));
        UUID recentProcessed = processed(now.minus(Duration.ofDays(8)));

        MessagingRetention.Result result = retention.cleanUp();

        assertThat(result.outbox()).isGreaterThanOrEqualTo(1);
        assertThat(exists("outbox_event", "id", oldPublished)).isFalse();
        assertThat(exists("outbox_event", "id", recentPublished)).isTrue();
        assertThat(exists("outbox_event", "id", oldUnpublished)).as("yayınlanmamış olay silinmez").isTrue();
        assertThat(exists("processed_event", "event_id", oldProcessed)).isFalse();
        assertThat(exists("processed_event", "event_id", recentProcessed)).isTrue();

        // Test verisini bırakma: yayınlanmamış satır outbox aktarıcısına takılmasın.
        jdbc.sql("delete from outbox_event where id in (:ids)").param("ids", java.util.List.of(recentPublished, oldUnpublished)).update();
        jdbc.sql("delete from processed_event where event_id = :id").param("id", recentProcessed).update();
    }

    private UUID outbox(Instant created, Instant published) {
        UUID id = UUID.randomUUID();
        // Yayınlanmamış satırı outbox aktarıcısı test sırasında yayınlayabilir; o zaman yayın zamanı "şimdi" olur ve
        // yine silinmemesi gerekir. İki durumda da satır kalır; test sonunda silinir.
        jdbc.sql("""
                insert into outbox_event (id, topic, message_key, event_type, payload, created_at, published_at)
                values (:id, 'motobayi.test.retention', 'k', 'Test', '{}'::jsonb, :created, :published)""")
                .param("id", id).param("created", Timestamp.from(created))
                .param("published", published == null ? null : Timestamp.from(published)).update();
        return id;
    }

    private UUID processed(Instant at) {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into processed_event (consumer, event_id, processed_at) values ('test', :id, :at)")
                .param("id", id).param("at", Timestamp.from(at)).update();
        return id;
    }

    private boolean exists(String table, String column, UUID id) {
        return jdbc.sql("select count(*) from " + table + " where " + column + " = :id").param("id", id).query(Long.class).single() > 0;
    }
}
