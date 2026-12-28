package com.deploy.deployment.reporter;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.store.*;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class DatabaseDeploymentReporter implements DeploymentReporter {
    private final DeploymentTaskMapper tasks;
    private final DeploymentLogMapper logs;

    @Override
    public void started(String id) {
        int updated = tasks.update(null, Wrappers.<DeploymentTask>lambdaUpdate()
                .eq(DeploymentTask::getId, id).eq(DeploymentTask::getStatus, DeploymentStatus.QUEUED)
                .set(DeploymentTask::getStatus, DeploymentStatus.RUNNING)
                .set(DeploymentTask::getStartedAt, OffsetDateTime.now()));
        if (updated != 1) throw new IllegalStateException("Task cannot be started");
    }
    @Override
    public void stepStarted(String id, String step) {
        int updated = tasks.update(null, Wrappers.<DeploymentTask>lambdaUpdate()
                .eq(DeploymentTask::getId, id).eq(DeploymentTask::getStatus, DeploymentStatus.RUNNING)
                .set(DeploymentTask::getCurrentStep, step));
        if (updated != 1) throw new IllegalStateException("Task is not running");
        log(id, step, "STEP STARTED");
    }
    @Override
    public void log(String id, String step, String message) {
        var entry = new DeploymentLog();
        entry.setTaskId(id);
        entry.setStep(step);
        entry.setMessage(truncate(message, 8000));
        entry.setCreatedAt(OffsetDateTime.now());
        logs.insert(entry);
    }
    @Override
    public void succeeded(DeploymentContext context) {
        int updated = tasks.update(null, Wrappers.<DeploymentTask>lambdaUpdate()
                .eq(DeploymentTask::getId, context.getTaskId()).eq(DeploymentTask::getStatus, DeploymentStatus.RUNNING)
                .set(DeploymentTask::getStatus, DeploymentStatus.SUCCESS)
                .set(DeploymentTask::getCommitSha, context.getCommitSha())
                .set(DeploymentTask::getArtifactKey, context.getArtifactKey())
                .set(DeploymentTask::getFinishedAt, OffsetDateTime.now()));
        if (updated != 1) throw new IllegalStateException("Task cannot be completed");
    }
    @Override
    public void failed(String id, String message) {
        tasks.update(null, Wrappers.<DeploymentTask>lambdaUpdate()
                .eq(DeploymentTask::getId, id)
                .in(DeploymentTask::getStatus, DeploymentStatus.QUEUED, DeploymentStatus.RUNNING)
                .set(DeploymentTask::getStatus, DeploymentStatus.FAILED)
                .set(DeploymentTask::getErrorMessage, truncate(message, 2000))
                .set(DeploymentTask::getFinishedAt, OffsetDateTime.now()));
    }
    private static String truncate(String value, int limit) {
        if (value == null) return "";
        // PostgreSQL text 不接受 NUL 字符。
        value = value.replace("\u0000", "");
        return value.length() > limit ? value.substring(0, limit) : value;
    }
}
