package com.motobayi.bootstrap.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * "Bugün" tek bir yerden gelir. Kodda {@code LocalDate.now()} yerine {@code LocalDate.now(clock)} kullanılır;
 * böylece sunucu UTC'de çalışsa da iş günü Türkiye saatine göre belirlenir ve testler tarihi sabitleyebilir.
 */
@Configuration
class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Europe/Istanbul"));
    }
}
