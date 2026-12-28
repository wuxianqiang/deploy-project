package com.deploy.deployment.step;

import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.pipeline.DeployStep;
import com.deploy.deployment.reporter.DeploymentReporter;
import com.deploy.deployment.runner.DockerRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(20)
@RequiredArgsConstructor
public class InstallStep implements DeployStep {
    private final DockerRunner docker;
    private final DeploymentReporter reporter;
    @Override public String name() { return "INSTALL"; }
    @Override public void execute(DeploymentContext context) throws Exception {
        docker.run(context, name(), context.getRequest().installCommand(),
                line -> reporter.log(context.getTaskId(), name(), line));
    }
}
