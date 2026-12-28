package com.deploy.deployment.runner;

import com.deploy.deployment.context.DeploymentContext;
import java.util.function.Consumer;

/** 容器运行适配器，后续可以替换为 Docker Engine SDK 或远程 Runner。 */
public interface DockerRunner {
    void run(DeploymentContext context, String step, String command, Consumer<String> log) throws Exception;
}
