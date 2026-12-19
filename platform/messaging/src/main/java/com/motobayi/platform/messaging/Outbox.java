package com.motobayi.platform.messaging;

/**
 * Modüllerin olay yayınladığı tek kapı. Olay hemen Kafka'ya gitmez: çağıranın transaction'ında outbox tablosuna yazılır,
 * commit olduktan sonra {@link OutboxRelay} tarafından gönderilir. Böylece "veri kaydedildi ama olay kayboldu" ya da
 * "olay gitti ama veri geri alındı" durumları oluşmaz.
 */
public interface Outbox {

    /**
     * @param topic     hedef Kafka topic'i
     * @param key       sıralama anahtarı (genellikle kaydın id'si): aynı anahtarın olayları sırasıyla işlenir
     * @param eventType olayın adı (ör. WorkOrderCompleted); mesaj başlığında taşınır
     * @param payload   JSON'a çevrilecek olay gövdesi
     * @return olayın kimliği; tüketiciler tekrarları bu kimlikle ayıklar
     */
    java.util.UUID publish(String topic, String key, String eventType, Object payload);
}
