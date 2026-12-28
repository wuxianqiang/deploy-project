package com.deploy.deployment.pipeline;

import com.deploy.deployment.context.DeploymentContext;

public interface DeployStep {
    String name();
    void execute(DeploymentContext context) throws Exception;
}
