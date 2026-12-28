package com.deploy.deployment.step;

import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.pipeline.DeployStep;
import com.deploy.deployment.reporter.DeploymentReporter;
import com.deploy.deployment.runner.DockerRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(30)
@RequiredArgsConstructor
public class BuildStep implements DeployStep {
    private final DockerRunner docker;
    private final DeploymentReporter reporter;
    @Override public String name() { return "BUILD"; }
    @Override public void execute(DeploymentContext context) throws Exception {
        docker.run(context, name(), context.getRequest().buildCommand(),
                line -> reporter.log(context.getTaskId(), name(), line));
    }
}
