package com.deploy.deployment.step;

import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.pipeline.DeployStep;
import com.deploy.deployment.reporter.DeploymentReporter;
import com.deploy.deployment.runner.GitRunner;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
@RequiredArgsConstructor
public class CloneStep implements DeployStep {
    private final GitRunner git;
    private final DeploymentReporter reporter;
    @Override public String name() { return "CLONE"; }
    @Override public void execute(DeploymentContext context) throws Exception {
        context.setCommitSha(git.cloneRepository(context, line -> reporter.log(context.getTaskId(), name(), line)));
    }
}
