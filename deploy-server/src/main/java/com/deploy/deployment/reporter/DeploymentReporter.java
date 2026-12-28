package com.deploy.deployment.reporter;

import com.deploy.deployment.context.DeploymentContext;

/** 所有状态、日志的写入集中在 Reporter，Step 只处理自身业务。 */
public interface DeploymentReporter {
    void started(String taskId);
    void stepStarted(String taskId, String step);
    void log(String taskId, String step, String message);
    void succeeded(DeploymentContext context);
    void failed(String taskId, String message);
}
