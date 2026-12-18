package com.motobayi.support;

import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Tüm entegrasyon testlerinin ortak kurulumu: gerçek HTTP portu, Testcontainers ile PostgreSQL + Redis,
 * test JWT'leri ve {@code RestTestClient}. Sentetik seed verisi (db/seed) yüklüdür.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import({InfrastructureContainers.class, TestSecurityConfig.class})
@ActiveProfiles("test")
public @interface IntegrationTest {
}
