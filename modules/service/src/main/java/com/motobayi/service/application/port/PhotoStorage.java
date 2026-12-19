package com.motobayi.service.application.port;

import java.net.URI;
import java.time.Duration;

/**
 * Dosya deposu (S3 uyumlu). Uygulama yalnızca bu arayüzü bilir; MinIO, AWS S3 ya da testte sahte bir depo takılabilir.
 */
public interface PhotoStorage {

    void put(String key, byte[] content, String contentType);

    /** Tarayıcının dosyayı doğrudan depodan, kısa süreliğine indirebileceği imzalı adres. */
    URI temporaryUrl(String key, Duration validFor);

    void delete(String key);
}
