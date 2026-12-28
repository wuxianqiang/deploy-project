package com.deploy.deployment.step;

import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.pipeline.DeployStep;
import com.deploy.deployment.reporter.DeploymentReporter;
import com.deploy.deployment.storage.ArtifactPackager;
import com.deploy.deployment.storage.ArtifactStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(40)
@RequiredArgsConstructor
public class UploadStep implements DeployStep {
    private final ArtifactPackager packager;
    private final ArtifactStorage storage;
    private final DeploymentReporter reporter;
    @Override public String name() { return "ARTIFACT"; }
    @Override public void execute(DeploymentContext context) throws Exception {
        context.setArtifact(packager.pack(context));
        var request = context.getRequest();
        String key = "projects/" + request.projectKey() + "/" + request.environment() + "/" +
                context.getTaskId() + "/artifact.zip";
        context.setArtifactKey(storage.upload(context.getArtifact(), key));
        reporter.log(context.getTaskId(), name(), "Artifact stored: " + key);
    }
}
