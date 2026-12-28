package com.deploy.deployment.executor;

import com.deploy.deployment.api.DeploymentRequest;
import com.deploy.deployment.config.DeploymentProperties;
import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.pipeline.DeployStep;
import com.deploy.deployment.reporter.DeploymentReporter;
import java.nio.file.*;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class DeployExecutor {
    private final List<DeployStep> steps;
    private final DeploymentReporter reporter;
    private final DeploymentProperties properties;

    /** Spring 按 @Order 注入步骤；发生错误即停止后续步骤。 */
    public void execute(String taskId, DeploymentRequest request) {
        Path workspace = null;
        String step = "PREPARE";
        try {
            reporter.started(taskId);
            Path root = properties.workspaceRoot().toAbsolutePath().normalize();
            Files.createDirectories(root);
            // 使用独立工作目录，不能复用其他部署任务的源码。
            workspace = Files.createTempDirectory(root, taskId + "-");
            var context = new DeploymentContext(taskId, request, workspace);
            for (DeployStep next : steps) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Task interrupted");
                step = next.name();
                reporter.stepStarted(taskId, step);
                next.execute(context);
                reporter.log(taskId, step, "STEP SUCCEEDED");
            }
            if (context.getArtifactKey() == null) throw new IllegalStateException("No artifact stored");
            reporter.succeeded(context);
        } catch (Exception e) {
            String message = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage());
            try {
                reporter.failed(taskId, message);
                reporter.log(taskId, step, "FAILED: " + message);
            } catch (Exception reportingError) {
                log.error("Cannot persist deployment failure for {}", taskId, reportingError);
            }
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("Deployment {} failed at {}: {}", taskId, step, e.getClass().getSimpleName());
        } finally {
            if (workspace != null) {
                try (var paths = Files.walk(workspace)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList())
                        Files.deleteIfExists(path);
                } catch (Exception e) {
                    log.warn("Could not clean workspace for {}", taskId, e);
                }
            }
        }
    }
}
