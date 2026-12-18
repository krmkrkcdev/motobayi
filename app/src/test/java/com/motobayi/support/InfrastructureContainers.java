package com.motobayi.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Entegrasyon testleri için gerçek altyapı: PostgreSQL ve Redis (taklit değil).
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
}
