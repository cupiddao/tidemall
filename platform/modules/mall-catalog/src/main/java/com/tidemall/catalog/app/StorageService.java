package com.tidemall.catalog.app;

import com.tidemall.catalog.api.StorageApi;
import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.PutBucketPolicyRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.util.Locale;
import java.util.UUID;

@Service
public class StorageService implements StorageApi {

    private final StorageProperties properties;
    private final S3Client client;

    public StorageService(StorageProperties properties) {
        this.properties = properties;
        if (properties.isEnabled()) {
            if (properties.getEndpoint() == null || properties.getEndpoint().isBlank()) {
                throw new IllegalStateException("tidemall.storage.endpoint is required when storage is enabled");
            }
            this.client = S3Client.builder()
                    .endpointOverride(URI.create(properties.getEndpoint()))
                    .region(Region.of(properties.getRegion()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(properties.getAccessKey(), properties.getSecretKey())))
                    .forcePathStyle(true)
                    .build();
        } else {
            this.client = null;
        }
    }

    @Override
    public StoredFile upload(UUID merchantId, String filename, String contentType, byte[] data) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        return upload("products/" + merchantId, filename, contentType, data);
    }

    @Override
    public StoredFile upload(String folder, String filename, String contentType, byte[] data) {
        if (client == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "object storage is not configured (tidemall.storage.enabled=false)");
        }
        if (folder == null || !folder.matches("[a-z0-9/_-]+")) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid upload folder");
        }
        if (data == null || data.length == 0) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "file is required");
        }
        if (data.length > 5 * 1024 * 1024) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "file must not exceed 5MB");
        }
        String key = folder + "/" + UUID.randomUUID() + "-" + safeName(filename);
        ensureBucket();
        client.putObject(PutObjectRequest.builder()
                        .bucket(properties.getBucket())
                        .key(key)
                        .contentType(contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType)
                        .build(),
                RequestBody.fromBytes(data));
        String base = properties.getPublicBaseUrl() == null || properties.getPublicBaseUrl().isBlank()
                ? properties.getEndpoint().replaceAll("/+$", "") + "/" + properties.getBucket()
                : properties.getPublicBaseUrl().replaceAll("/+$", "");
        return new StoredFile(key, base + "/" + key);
    }

    private void ensureBucket() {
        try {
            client.headBucket(HeadBucketRequest.builder().bucket(properties.getBucket()).build());
        } catch (NoSuchBucketException ex) {
            client.createBucket(CreateBucketRequest.builder().bucket(properties.getBucket()).build());
        }
        if (properties.isPublicRead()) {
            String policy = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\","
                    + "\"Principal\":{\"AWS\":[\"*\"]},\"Action\":[\"s3:GetObject\"],"
                    + "\"Resource\":[\"arn:aws:s3:::" + properties.getBucket() + "/*\"]}]}";
            client.putBucketPolicy(PutBucketPolicyRequest.builder()
                    .bucket(properties.getBucket()).policy(policy).build());
        }
    }

    private static String safeName(String filename) {
        String value = filename == null ? "file" : filename.toLowerCase(Locale.ROOT);
        value = value.replaceAll("[^a-z0-9._-]", "_");
        if (value.length() > 80) {
            value = value.substring(value.length() - 80);
        }
        return value.isBlank() ? "file" : value;
    }
}
