package com.motobayi.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Entegrasyon testleri için gerçek altyapı: PostgreSQL, Redis, Kafka ve S3 uyumlu dosya deposu (taklit değil).
 *
 * <p>{@code @ServiceConnection} sayesinde Spring Boot konteynerlerin rastgele portlarını
 * bağlantı ayarlarına kendisi bağlar. Aynı JVM'deki tüm testler bu konteynerleri paylaşır
 * (Spring test context cache), bu yüzden testler hızlı kalır.
 */
@TestConfiguration(proxyBeanMethods = false)
public class InfrastructureContainers {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>("redis:7.4-alpine").withExposedPorts(6379);
    }

    /** Modüller arası olaylar için gerçek Kafka (compose.yaml ile aynı imaj, KRaft modu). */
    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka:3.9.1");
    }

    /** Fotoğraflar için SeaweedFS (compose.yaml ile aynı imaj). S3 için Spring'in hazır bağlantısı yok; adresi elle veriyoruz. */
    @Bean
    GenericContainer<?> objectStore() {
        return new GenericContainer<>("chrislusf/seaweedfs:4.58")
                .withCommand("mini", "-dir=/data")
                .withEnv("AWS_ACCESS_KEY_ID", "test")
                .withEnv("AWS_SECRET_ACCESS_KEY", "test-secret")
                .withExposedPorts(8333)
                .waitingFor(Wait.forHttp("/").forPort(8333).forStatusCodeMatching(code -> code > 0));
    }

    @Bean
    DynamicPropertyRegistrar objectStoreProperties(GenericContainer<?> objectStore) {
        return registry -> {
            registry.add("motobayi.storage.endpoint", () -> "http://%s:%d".formatted(objectStore.getHost(), objectStore.getMappedPort(8333)));
            registry.add("motobayi.storage.access-key", () -> "test");
            registry.add("motobayi.storage.secret-key", () -> "test-secret");
            registry.add("motobayi.storage.bucket", () -> "test-photos");
        };
    }
}
