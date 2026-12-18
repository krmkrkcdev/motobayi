package com.motobayi.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Entegrasyon testleri için gerçek PostgreSQL (H2 gibi bir taklit değil).
 *
 * <p>{@code @ServiceConnection} sayesinde Spring Boot, konteynerin rastgele portunu ve şifresini
 * datasource ayarlarına kendisi bağlar; elle URL yazmayız. Aynı JVM'deki tüm testler bu tek
 * konteyneri paylaşır (Spring test context cache), bu yüzden testler hızlı kalır.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine");
    }
}
