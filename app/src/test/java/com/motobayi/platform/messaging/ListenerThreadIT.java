package com.motobayi.platform.messaging;

import com.motobayi.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kafka dinleyicileri normal (platform) thread'de çalışmalı: Java 21'de sanal thread'de çalışırlarsa kapanırken
 * kilitlenebilirler (ADR-0017). Spring Boot, sanal thread'ler açıkken onları da sanal yapar; bu test o varsayılanın
 * sessizce geri gelmesini önler.
 */
@IntegrationTest
class ListenerThreadIT {

    @Autowired
    KafkaListenerEndpointRegistry registry;

    @Test
    void listenersRunOnPlatformThreads() {
        assertThat(registry.getListenerContainers()).isNotEmpty().allSatisfy(container -> {
            var executor = container.getContainerProperties().getListenerTaskExecutor();
            assertThat(executor).isNotNull();
            boolean virtual = CompletableFuture.supplyAsync(() -> Thread.currentThread().isVirtual(), executor).join();
            assertThat(virtual).as("%s sanal thread'de mi", container.getListenerId()).isFalse();
        });
    }
}
