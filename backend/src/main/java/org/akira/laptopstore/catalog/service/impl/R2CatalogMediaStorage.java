package org.akira.laptopstore.catalog.service.impl;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.akira.laptopstore.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;
import java.time.Duration;

@Slf4j
@Component
@ConditionalOnProperty(name = "app.media.r2.enabled", havingValue = "true")
public class R2CatalogMediaStorage {
    private final S3Client client;
    private final String bucket;

    public R2CatalogMediaStorage(
            @Value("${app.media.r2.endpoint}") String endpoint,
            @Value("${app.media.r2.bucket}") String bucket,
            @Value("${app.media.r2.access-key-id}") String accessKeyId,
            @Value("${app.media.r2.secret-access-key}") String secretAccessKey) {
        Assert.hasText(endpoint, "MEDIA_R2_ENDPOINT is required when MEDIA_R2_ENABLED=true");
        Assert.hasText(bucket, "MEDIA_R2_BUCKET is required when MEDIA_R2_ENABLED=true");
        Assert.hasText(accessKeyId, "MEDIA_R2_ACCESS_KEY_ID is required when MEDIA_R2_ENABLED=true");
        Assert.hasText(secretAccessKey, "MEDIA_R2_SECRET_ACCESS_KEY is required when MEDIA_R2_ENABLED=true");
        this.bucket = bucket;
        URI endpointUri = URI.create(endpoint);
        boolean loopback = "127.0.0.1".equals(endpointUri.getHost()) || "localhost".equals(endpointUri.getHost());
        Assert.isTrue(endpointUri.getHost() != null
                        && ("https".equals(endpointUri.getScheme()) || (loopback && "http".equals(endpointUri.getScheme()))),
                "MEDIA_R2_ENDPOINT must use HTTPS outside localhost");
        this.client = S3Client.builder()
                .endpointOverride(endpointUri)
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(true)
                        .chunkedEncodingEnabled(false)
                        .build())
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(3)))
                .overrideConfiguration(config -> config.apiCallAttemptTimeout(Duration.ofSeconds(6))
                        .apiCallTimeout(Duration.ofSeconds(12)))
                .build();
    }

    void put(String key, String contentType, byte[] content) {
        try {
            client.putObject(request -> request.bucket(bucket).key(key).contentType(contentType),
                    RequestBody.fromBytes(content));
        } catch (SdkException ex) {
            log.warn("R2 upload failed for {} ({})", key, ex.getClass().getSimpleName());
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "MEDIA_STORAGE_UNAVAILABLE",
                    "Không thể lưu ảnh lên kho lưu trữ. Vui lòng thử lại.");
        }
    }

    void deleteAfterRollback(String key) {
        try {
            client.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException ex) {
            log.warn("R2 rollback cleanup failed for {} ({})", key, ex.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void close() {
        client.close();
    }
}
