package com.motobayi.platform.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;

/**
 * Mesajlaşma tablolarının sınırsız büyümesini önler.
 *
 * <ul>
 *   <li><b>outbox_event:</b> yayınlanmış olaylar {@code outbox-retention} (varsayılan 7 gün) sonra silinir. Yayınlanmamış
 *       olaya asla dokunulmaz.</li>
 *   <li><b>processed_event:</b> tüketicilerin "bunu işledim" kayıtları {@code processed-retention} (varsayılan 30 gün)
 *       sonra silinir. Bu süre Kafka'nın mesaj saklama süresinden (varsayılan 7 gün) uzun olmalı: aksi halde silinmiş bir
 *       kayıt yüzünden yeniden teslim edilen eski bir olay ikinci kez işlenebilir.</li>
 *   <li>Silme küçük parçalar halinde ({@code batch}): tek dev DELETE uzun kilit ve büyük WAL üretir.</li>
 * </ul>
 */
@Component
class MessagingRetention {

    private static final Logger log = LoggerFactory.getLogger(MessagingRetention.class);

    private final JdbcClient jdbc;
    private final Clock clock;
    private final Duration outboxRetention;
    private final Duration processedRetention;
    private final int batch;

    MessagingRetention(JdbcClient jdbc, Clock clock,
                       @Value("${motobayi.outbox.retention:P7D}") Duration outboxRetention,
                       @Value("${motobayi.outbox.processed-retention:P30D}") Duration processedRetention,
                       @Value("${motobayi.outbox.cleanup-batch:1000}") int batch) {
        if (!processedRetention.minus(outboxRetention).isPositive()) {
            throw new IllegalArgumentException("processed-retention, outbox-retention'dan uzun olmalı");
        }
        this.jdbc = jdbc;
        this.clock = clock;
        this.outboxRetention = outboxRetention;
        this.processedRetention = processedRetention;
        this.batch = batch;
    }

    record Result(int outbox, int processed) {
    }

    @Scheduled(fixedDelayString = "${motobayi.outbox.cleanup-interval:PT1H}", initialDelayString = "${motobayi.outbox.cleanup-interval:PT1H}")
    void scheduled() {
        Result r = cleanUp();
        if (r.outbox() + r.processed() > 0) {
            log.info("Mesajlaşma temizliği: {} outbox olayı, {} işlenmiş olay kaydı silindi", r.outbox(), r.processed());
        }
    }

    Result cleanUp() {
        Timestamp outboxBefore = Timestamp.from(clock.instant().minus(outboxRetention));
        Timestamp processedBefore = Timestamp.from(clock.instant().minus(processedRetention));
        int outbox = deleteInBatches("""
                delete from outbox_event where id in (
                    select id from outbox_event where published_at is not null and published_at < :before limit :batch)""", outboxBefore);
        int processed = deleteInBatches("""
                delete from processed_event where (consumer, event_id) in (
                    select consumer, event_id from processed_event where processed_at < :before limit :batch)""", processedBefore);
        return new Result(outbox, processed);
    }

    private int deleteInBatches(String sql, Timestamp before) {
        int total = 0;
        int deleted;
        do {
            deleted = jdbc.sql(sql).param("before", before).param("batch", batch).update();
            total += deleted;
        } while (deleted == batch);
        return total;
    }
}
