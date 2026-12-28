package com.deploy.deployment.context;

import com.deploy.deployment.api.DeploymentRequest;
import java.nio.file.Path;
import lombok.Getter;
import lombok.Setter;

/** 流水线运行时的纯数据对象，不持有 Service / Mapper / 连接。 */
@Getter
public final class DeploymentContext {
    private final String taskId;
    private final DeploymentRequest request;
    private final Path workspace;
    @Setter private String commitSha;
    @Setter private Path artifact;
    @Setter private String artifactKey;

    public DeploymentContext(String taskId, DeploymentRequest request, Path workspace) {
        this.taskId = taskId;
        this.request = request;
        this.workspace = workspace;
    }
    public Path repositoryDirectory() { return workspace.resolve("source"); }
}
