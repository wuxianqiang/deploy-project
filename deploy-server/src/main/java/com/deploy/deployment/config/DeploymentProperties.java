package com.deploy.deployment.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("deploy")
public record DeploymentProperties(Path workspaceRoot, List<String> allowedGitHosts,
        String nodeImage, Duration commandTimeout, int workers, int queueCapacity,
        long maxArtifactBytes, Minio minio) {
    public record Minio(String endpoint, String accessKey, String secretKey, String bucket) {}
}
