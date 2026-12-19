package com.motobayi.service.adapter.out.storage;

import com.motobayi.service.application.port.PhotoStorage;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

/**
 * S3 uyumlu depo (geliştirmede MinIO). MinIO için "path-style" adres gerekir: {@code host/bucket/key}
 * (AWS'nin varsayılanı {@code bucket.host/key} biçimidir ve yerel bir sunucuda çözülmez).
 */
@Component
@EnableConfigurationProperties(StorageProperties.class)
class S3PhotoStorage implements PhotoStorage {

    private final S3Client client;
    private final S3Presigner presigner;
    private final String bucket;
    private volatile boolean bucketReady;

    S3PhotoStorage(StorageProperties props) {
        var credentials = StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
        var pathStyle = S3Configuration.builder().pathStyleAccessEnabled(true).build();
        this.client = S3Client.builder()
                .endpointOverride(URI.create(props.endpoint()))
                .region(Region.of(props.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                .httpClient(UrlConnectionHttpClient.create())
                .build();
        this.presigner = S3Presigner.builder()
                .endpointOverride(URI.create(props.browserEndpoint()))
                .region(Region.of(props.region()))
                .credentialsProvider(credentials)
                .serviceConfiguration(pathStyle)
                .build();
        this.bucket = props.bucket();
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        ensureBucket();
        client.putObject(b -> b.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(content));
    }

    @Override
    public URI temporaryUrl(String key, Duration validFor) {
        try {
            return presigner.presignGetObject(b -> b.signatureDuration(validFor).getObjectRequest(g -> g.bucket(bucket).key(key)))
                    .url().toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void delete(String key) {
        client.deleteObject(b -> b.bucket(bucket).key(key));
    }

    /** Kova (bucket) yoksa ilk yüklemede açılır; uygulama açılışı depoya bağımlı olmaz. */
    private void ensureBucket() {
        if (bucketReady) {
            return;
        }
        try {
            client.headBucket(b -> b.bucket(bucket));
        } catch (NoSuchBucketException e) {
            client.createBucket(b -> b.bucket(bucket));
        }
        bucketReady = true;
    }
}
