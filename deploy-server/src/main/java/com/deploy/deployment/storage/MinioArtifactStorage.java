package com.deploy.deployment.storage;

import com.deploy.deployment.config.DeploymentProperties;
import io.minio.*;
import java.nio.file.Path;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MinioArtifactStorage implements ArtifactStorage {
    private final MinioClient client;
    private final DeploymentProperties properties;
    private boolean bucketReady;

    private synchronized void ensureBucket() throws Exception {
        if (!bucketReady) {
            String bucket = properties.minio().bucket();
            if (!client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build()))
                client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            bucketReady = true;
        }
    }

    @Override
    public String upload(Path archive, String key) throws Exception {
        ensureBucket();
        client.uploadObject(UploadObjectArgs.builder().bucket(properties.minio().bucket())
                .object(key).filename(archive.toString()).contentType("application/zip").build());
        return key;
    }
}
