package com.deploy.deployment.storage;

import java.nio.file.Path;

public interface ArtifactStorage {
    String upload(Path archive, String key) throws Exception;
}
