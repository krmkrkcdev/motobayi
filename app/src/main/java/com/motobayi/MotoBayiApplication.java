package com.motobayi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Uygulamanın giriş noktası. Kök pakette ({@code com.motobayi}) durduğu için component scan,
 * ayrı Maven modüllerinde olsa bile tüm {@code com.motobayi.*} modüllerini bulur.
 */
@SpringBootApplication
public class MotoBayiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MotoBayiApplication.class, args);
    }
}
