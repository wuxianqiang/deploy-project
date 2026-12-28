package com.deploy.deployment;

import com.deploy.deployment.api.DeploymentRequest;
import com.deploy.deployment.config.DeploymentProperties;
import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.runner.*;
import com.deploy.deployment.storage.ArtifactPackager;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class RunnerSafetyTest {
    @TempDir Path workspace;

    private DeploymentProperties properties() {
        return new DeploymentProperties(workspace, List.of("github.com"),
                "node:22-bookworm", Duration.ofMinutes(1), 1, 2, 1024 * 1024, null);
    }

    private DeploymentContext context(String output) {
        return new DeploymentContext("task-1",
                new DeploymentRequest("demo","test","git@github.com:demo/frontend.git","main",
                        "npm ci","npm run build",output), workspace);
    }

    @Test
    void streamsStdoutAndStderrAndFailsOnNonzeroExit() throws Exception {
        var executor = new ProcessCommandExecutor();
        List<String> logs = new ArrayList<>();
        String result = executor.run(List.of("sh","-c","echo first; echo second >&2"),
                workspace, Map.of(), Duration.ofSeconds(3), logs::add);
        assertThat(logs).containsExactly("first", "second");
        assertThat(result).contains("first","second");
        assertThatThrownBy(() -> executor.run(List.of("sh","-c","exit 7"), workspace,
                Map.of(), Duration.ofSeconds(3), logs::add)).hasMessageContaining("code 7");
    }

    @Test
    void terminatesTimedOutProcess() {
        var executor = new ProcessCommandExecutor();
        assertThatThrownBy(() -> executor.run(List.of("sleep","5"), workspace,
                Map.of(), Duration.ofMillis(100), s -> {})).isInstanceOf(TimeoutException.class);
    }

    @Test
    void dockerBuildUsesArgumentListAndTriesCleanupOnFailure() throws Exception {
        var context = context("dist");
        Files.createDirectory(context.repositoryDirectory());
        CommandExecutor commands = mock(CommandExecutor.class);
        when(commands.run(anyList(), any(), anyMap(), any(), any())).thenThrow(new TimeoutException("timeout")).thenReturn("");
        var docker = new CliDockerRunner(commands, properties());
        assertThatThrownBy(() -> docker.run(context, "BUILD", "npm run build && echo ok", s -> {}))
                .isInstanceOf(TimeoutException.class);
        verify(commands).run(argThat(args -> args.get(0).equals("docker") && args.get(1).equals("run")
                && args.contains("--cap-drop") && args.contains("--user")
                && args.get(args.size()-1).equals("npm run build && echo ok")
                && args.stream().noneMatch(a -> a.contains("docker.sock"))), any(), anyMap(), any(), any());
        verify(commands).run(eq(List.of("docker","rm","-f","deploy-task-1-build")), any(), anyMap(), any(), any());
    }

    @Test
    void gitUsesServerSshPolicyAndRecordsCommit() throws Exception {
        var context = context("dist");
        var commands = mock(CommandExecutor.class);
        String sha = "b".repeat(40);
        when(commands.run(anyList(), any(), anyMap(), any(), any())).thenReturn("").thenReturn(sha + "\n");
        var policy = new RepositoryPolicy(properties());
        assertThat(new GitRunner(commands, properties(), policy).cloneRepository(context, line -> {}))
                .isEqualTo(sha);
        verify(commands).run(argThat(args -> args.contains("clone") && args.contains("--") &&
                        args.contains("git@github.com:demo/frontend.git")),
                eq(workspace), argThat(env -> env.get("GIT_SSH_COMMAND").contains("StrictHostKeyChecking=yes")),
                any(), any());
        var rejected = new DeploymentRequest("demo","test","git@unknown.invalid:demo/frontend.git","main",
                "npm ci","npm run build","dist");
        assertThatThrownBy(() -> policy.validate(rejected)).hasMessageContaining("not allowed");
    }

    @Test
    void rejectsAbsoluteAndTraversalArtifactDirectories() {
        assertThatThrownBy(() -> RepositoryPolicy.outputPath("../dist")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RepositoryPolicy.outputPath("/tmp/dist")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RepositoryPolicy.outputPath(".git")).isInstanceOf(IllegalArgumentException.class);
        assertThat(RepositoryPolicy.outputPath("packages/site/dist")).isEqualTo(Path.of("packages/site/dist"));
    }

    @Test
    void rejectsSymlinksInArtifacts() throws Exception {
        var context = context("dist");
        Path dist = Files.createDirectories(context.repositoryDirectory().resolve("dist"));
        Files.writeString(dist.resolve("index.html"), "index");
        Path privateFile = Files.writeString(workspace.resolve("private.txt"), "private");
        Files.createSymbolicLink(dist.resolve("leak.txt"), privateFile);
        assertThatThrownBy(() -> new ArtifactPackager(properties()).pack(context))
                .hasMessageContaining("Symbolic links");
        assertThat(workspace.resolve("artifact.zip")).doesNotExist();
    }
}
