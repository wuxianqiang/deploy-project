package com.deploy.deployment.store;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
@TableName("deployment_task")
public class DeploymentTask {
    @TableId(type = IdType.INPUT)
    private String id;
    private String projectKey;
    private String environment;
    private String repository;
    private String branch;
    private String installCommand;
    private String buildCommand;
    private String outputDirectory;
    private DeploymentStatus status;
    private String currentStep;
    private String commitSha;
    private String artifactKey;
    private String errorMessage;
    private OffsetDateTime createdAt;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;
}
