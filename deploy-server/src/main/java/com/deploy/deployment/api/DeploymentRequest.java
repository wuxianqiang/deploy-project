package com.deploy.deployment.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 命令及产物目录由项目配置决定；SSH 凭据只由服务端配置。 */
public record DeploymentRequest(
        @NotBlank @Pattern(regexp="[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}") String projectKey,
        @NotBlank @Pattern(regexp="[a-zA-Z0-9][a-zA-Z0-9_-]{0,39}") String environment,
        @NotBlank @Size(max=500) String repository,
        @NotBlank @Size(max=200) String branch,
        @NotBlank @Size(max=1000) String installCommand,
        @NotBlank @Size(max=1000) String buildCommand,
        @NotBlank @Size(max=300) String outputDirectory) {}
