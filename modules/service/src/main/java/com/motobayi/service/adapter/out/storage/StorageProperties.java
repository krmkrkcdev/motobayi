package com.motobayi.service.adapter.out.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Nesne deposu ayarları ({@code motobayi.storage.*}).
 *
 * @param endpoint       uygulamanın depoya bağlandığı adres (ör. http://localhost:19000)
 * @param publicEndpoint tarayıcının imzalı adreslerle ulaştığı adres; boşsa {@code endpoint}. Uygulama konteynerde
 *                       çalışınca iç adres (minio:9000) tarayıcıdan erişilemez, o zaman bu ayrı verilir.
 */
@ConfigurationProperties("motobayi.storage")
public record StorageProperties(String endpoint, String publicEndpoint, String region, String accessKey, String secretKey,
                                String bucket) {

    public String browserEndpoint() {
        return publicEndpoint == null || publicEndpoint.isBlank() ? endpoint : publicEndpoint;
    }
}
