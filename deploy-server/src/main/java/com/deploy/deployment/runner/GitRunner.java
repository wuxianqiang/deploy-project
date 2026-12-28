package com.deploy.deployment.runner;

import com.deploy.deployment.config.DeploymentProperties;
import com.deploy.deployment.context.DeploymentContext;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class GitRunner {
    private final CommandExecutor executor;
    private final DeploymentProperties properties;
    private final RepositoryPolicy policy;

    public String cloneRepository(DeploymentContext context, Consumer<String> log) throws Exception {
        var request = context.getRequest();
        policy.validate(request);
        var env = Map.of("GIT_SSH_COMMAND", "ssh -o BatchMode=yes -o StrictHostKeyChecking=yes",
                         "GIT_TERMINAL_PROMPT", "0");
        executor.run(List.of("git", "-c", "protocol.file.allow=never", "clone",
                        "--depth", "1", "--single-branch", "--branch", request.branch(), "--",
                        request.repository(), context.repositoryDirectory().toString()),
                context.getWorkspace(), env, properties.commandTimeout(), log);
        String sha = executor.run(List.of("git", "rev-parse", "HEAD"),
                context.repositoryDirectory(), env, properties.commandTimeout(), log).strip();
        if (!sha.matches("[0-9a-f]{40}|[0-9a-f]{64}")) throw new IllegalStateException("Invalid Git commit SHA");
        return sha;
    }
}
