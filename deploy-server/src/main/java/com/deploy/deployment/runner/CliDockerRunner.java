package com.deploy.deployment.runner;

import com.deploy.deployment.config.DeploymentProperties;
import com.deploy.deployment.context.DeploymentContext;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CliDockerRunner implements DockerRunner {
    private final CommandExecutor commands;
    private final DeploymentProperties properties;

    @Override
    public void run(DeploymentContext context, String step, String command, Consumer<String> log) throws Exception {
        var source = context.repositoryDirectory().toRealPath();
        if (source.toString().contains(",")) throw new IllegalStateException("Workspace path cannot contain comma");
        Object uid = Files.getAttribute(source, "unix:uid");
        Object gid = Files.getAttribute(source, "unix:gid");
        if (((Number) uid).longValue() == 0) throw new IllegalStateException("Run the deployment service as a non-root user");
        String name = "deploy-" + context.getTaskId() + "-" + step.toLowerCase(java.util.Locale.ROOT);
        // 只挂载待构建源码；不挂载 SSH 密钥、Docker socket 或服务端配置。
        var args = List.of("docker", "run", "--rm", "--init", "--name", name,
                "--memory", "2g", "--cpus", "2", "--pids-limit", "256",
                "--cap-drop", "ALL", "--security-opt", "no-new-privileges:true",
                "--user", uid + ":" + gid, "--env", "HOME=/tmp",
                "--mount", "type=bind,source=" + source + ",target=/workspace",
                "--workdir", "/workspace", properties.nodeImage(),
                "sh", "-lc", command);
        try {
            commands.run(args, context.getWorkspace(), Map.of(), properties.commandTimeout(), log);
        } catch (Exception failure) {
            // docker CLI 被超时终止时，daemon 上的容器可能仍在运行。
            // 如果线程被取消，先暂时清除中断标记以便清理，再恢复标记。
            boolean interrupted = Thread.interrupted() || failure instanceof InterruptedException;
            try {
                commands.run(List.of("docker", "rm", "-f", name), context.getWorkspace(),
                        Map.of(), Duration.ofSeconds(20), ignored -> {});
            } catch (Exception cleanup) {
                failure.addSuppressed(cleanup);
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
            throw failure;
        }
    }
}
