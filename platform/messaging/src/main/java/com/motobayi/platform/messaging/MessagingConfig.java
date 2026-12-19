package com.motobayi.platform.messaging;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.ExponentialBackOff;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableScheduling
public class MessagingConfig {

    public static final String DEAD_LETTER_SUFFIX = "-dlt";   // Spring Kafka 4 kuralı

    /**
     * Tüketici hata verirse: artan beklemeyle birkaç kez yeniden dene, yine olmazsa mesajı "{topic}-dlt"ye (dead letter)
     * taşı (aynı bölüm numarasına). Böylece bozuk bir mesaj kuyruğu sonsuza kadar tıkamaz ve kaybolmaz; incelenip yeniden gönderilebilir.
     */
    @Bean
    CommonErrorHandler kafkaErrorHandler(KafkaOperations<?, ?> kafka) {
        var backOff = new ExponentialBackOff(500, 2.0);
        backOff.setMaxAttempts(3);
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, ex) -> new TopicPartition(record.topic() + DEAD_LETTER_SUFFIX, record.partition()));
        return new DefaultErrorHandler(recoverer, backOff);
    }

    /**
     * Bir topic ve onun dead letter topic'i. Broker'da otomatik topic açma kapalı (compose.yaml); topic'leri uygulama
     * açıkça tanımlar, böylece bölüm sayısı ve adlar kodda görünür.
     */
    public static KafkaAdmin.NewTopics topicsWithDeadLetter(String... names) {
        List<NewTopic> topics = new ArrayList<>();
        for (String name : names) {
            topics.add(TopicBuilder.name(name).partitions(3).replicas(1).build());
            topics.add(TopicBuilder.name(name + DEAD_LETTER_SUFFIX).partitions(3).replicas(1).build());
        }
        return new KafkaAdmin.NewTopics(topics.toArray(NewTopic[]::new));
    }
}
