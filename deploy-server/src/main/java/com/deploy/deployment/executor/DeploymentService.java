package com.deploy.deployment.executor;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.deploy.deployment.api.DeploymentRequest;
import com.deploy.deployment.reporter.DeploymentReporter;
import com.deploy.deployment.runner.RepositoryPolicy;
import com.deploy.deployment.store.*;
import jakarta.annotation.PostConstruct;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeploymentService {
    private final DeploymentTaskMapper tasks;
    private final DeploymentLogMapper logs;
    private final RepositoryPolicy policy;
    private final DeployExecutor pipeline;
    private final DeploymentReporter reporter;
    private final Executor workers;

    public DeploymentService(DeploymentTaskMapper tasks, DeploymentLogMapper logs, RepositoryPolicy policy,
            DeployExecutor pipeline, DeploymentReporter reporter, @Qualifier("deploymentWorkers") Executor workers) {
        this.tasks = tasks;
        this.logs = logs;
        this.policy = policy;
        this.pipeline = pipeline;
        this.reporter = reporter;
        this.workers = workers;
    }

    /** 仅适用于单实例 Runner。进程重启后，之前丢失的内存任务不会被当成仍在执行。 */
    @PostConstruct
    void markInterruptedTasks() {
        tasks.update(null, Wrappers.<DeploymentTask>lambdaUpdate()
                .in(DeploymentTask::getStatus, DeploymentStatus.QUEUED, DeploymentStatus.RUNNING)
                .set(DeploymentTask::getStatus, DeploymentStatus.FAILED)
                .set(DeploymentTask::getErrorMessage, "Runner restarted; submit a new deployment")
                .set(DeploymentTask::getFinishedAt, OffsetDateTime.now()));
    }

    public String create(DeploymentRequest request) {
        policy.validate(request);
        var task = new DeploymentTask();
        String id = UUID.randomUUID().toString();
        task.setId(id); task.setProjectKey(request.projectKey()); task.setEnvironment(request.environment());
        task.setRepository(request.repository()); task.setBranch(request.branch());
        task.setInstallCommand(request.installCommand()); task.setBuildCommand(request.buildCommand());
        task.setOutputDirectory(request.outputDirectory()); task.setStatus(DeploymentStatus.QUEUED);
        task.setCreatedAt(OffsetDateTime.now());
        // 先提交数据库记录，再投递异步任务；不把这两步放在同一个未提交事务内。
        tasks.insert(task);
        try {
            workers.execute(() -> pipeline.execute(id, request));
        } catch (RejectedExecutionException e) {
            reporter.failed(id, "Deployment queue is full; submit again later");
        }
        return id;
    }

    public DeploymentTask detail(String id) {
        var task = tasks.selectById(id);
        if (task == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Deployment not found");
        return task;
    }

    public List<DeploymentTask> list(String projectKey, String environment, int limit) {
        return tasks.selectList(Wrappers.<DeploymentTask>lambdaQuery()
                .eq(projectKey != null, DeploymentTask::getProjectKey, projectKey)
                .eq(environment != null, DeploymentTask::getEnvironment, environment)
                .orderByDesc(DeploymentTask::getCreatedAt)
                .last("LIMIT " + Math.max(1, Math.min(limit, 100))));
    }

    public List<DeploymentLog> logs(String id, long after, int limit) {
        detail(id);
        return logs.selectList(Wrappers.<DeploymentLog>lambdaQuery()
                .eq(DeploymentLog::getTaskId, id).gt(DeploymentLog::getId, after)
                .orderByAsc(DeploymentLog::getId)
                .last("LIMIT " + Math.max(1, Math.min(limit, 200))));
    }
}
