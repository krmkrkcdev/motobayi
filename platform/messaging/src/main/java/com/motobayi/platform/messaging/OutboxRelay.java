package com.motobayi.platform.messaging;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Outbox'taki yayınlanmamış olayları sırayla Kafka'ya gönderir.
 *
 * <ul>
 *   <li>{@code FOR UPDATE SKIP LOCKED}: uygulamanın birden çok örneği çalışsa da her satırı tek bir örnek alır.</li>
 *   <li>Bir gönderim başarısız olursa grup orada kesilir: aynı anahtarın sonraki olayı öne geçmesin (sıra korunur).
 *       Satırın deneme sayısı ve hatası yazılır, bir sonraki turda yeniden denenir.</li>
 *   <li>Kafka'ya gönderip veritabanına "yayınlandı" yazamadan çökerse olay tekrar gönderilir. Teslim "en az bir kez"dir;
 *       bu yüzden tüketiciler {@link ProcessedEvents} ile tekrarları ayıklar.</li>
 * </ul>
 */
@Component
class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int batchSize;

    OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate tx, Clock clock,
                @Value("${motobayi.outbox.batch-size:100}") int batchSize) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.tx = tx;
        this.clock = clock;
        this.batchSize = batchSize;
    }

    record Pending(UUID id, String topic, String key, String type, String payload) {
    }

    @Scheduled(fixedDelayString = "${motobayi.outbox.poll-interval:1s}")
    void relay() {
        Integer sent;
        do {
            sent = tx.execute(status -> relayBatch());
        } while (sent != null && sent == batchSize);
    }

    /** @return gönderilen olay sayısı */
    int relayBatch() {
        List<Pending> pending = jdbc.sql("""
                        select id, topic, message_key, event_type, payload::text as payload from outbox_event
                        where published_at is null order by created_at limit :limit for update skip locked""")
                .param("limit", batchSize)
                .query((rs, n) -> new Pending(rs.getObject("id", UUID.class), rs.getString("topic"), rs.getString("message_key"),
                        rs.getString("event_type"), rs.getString("payload")))
                .list();
        int sent = 0;
        for (Pending p : pending) {
            try {
                var record = new ProducerRecord<>(p.topic(), p.key(), p.payload());
                record.headers().add(EventHeaders.EVENT_ID, p.id().toString().getBytes(StandardCharsets.UTF_8));
                record.headers().add(EventHeaders.EVENT_TYPE, p.type().getBytes(StandardCharsets.UTF_8));
                kafka.send(record).get(10, TimeUnit.SECONDS);
                jdbc.sql("update outbox_event set published_at = :at, attempts = attempts + 1, last_error = null where id = :id")
                        .param("at", Timestamp.from(clock.instant())).param("id", p.id()).update();
                sent++;
            } catch (Exception e) {
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                String error = String.valueOf(e.getMessage());
                log.warn("Outbox olayı gönderilemedi, sonra yeniden denenecek: {} {} ({})", p.type(), p.id(), error);
                jdbc.sql("update outbox_event set attempts = attempts + 1, last_error = :error where id = :id")
                        .param("error", error.length() > 1000 ? error.substring(0, 1000) : error).param("id", p.id()).update();
                break;
            }
        }
        return sent;
    }
}
