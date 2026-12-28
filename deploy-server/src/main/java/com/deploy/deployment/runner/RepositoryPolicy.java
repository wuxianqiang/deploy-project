package com.deploy.deployment.runner;

import com.deploy.deployment.api.DeploymentRequest;
import com.deploy.deployment.config.DeploymentProperties;
import java.nio.file.Path;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** 只允许管理员配置的 Git SSH 主机，不接受 HTTP、任意 SSH 参数或本地路径。 */
@Component
public class RepositoryPolicy {
    private static final Pattern REPO = Pattern.compile(
            "^(?:git@([a-zA-Z0-9.-]+):|ssh://git@([a-zA-Z0-9.-]+)/)([a-zA-Z0-9_.-]+(?:/[a-zA-Z0-9_.-]+)+)$");
    private final DeploymentProperties properties;

    public RepositoryPolicy(DeploymentProperties properties) { this.properties = properties; }

    public void validate(DeploymentRequest request) {
        var matcher = REPO.matcher(request.repository());
        if (!matcher.matches()) throw new IllegalArgumentException("repository must use Git SSH");
        String host = matcher.group(1) == null ? matcher.group(2) : matcher.group(1);
        if (properties.allowedGitHosts().stream().noneMatch(host::equalsIgnoreCase))
            throw new IllegalArgumentException("Git host is not allowed");
        for (String segment : matcher.group(3).split("/"))
            if (segment.equals(".") || segment.equals("..") || segment.startsWith("-"))
                throw new IllegalArgumentException("Invalid repository path");
        String branch = request.branch();
        if (!branch.matches("[a-zA-Z0-9_][a-zA-Z0-9_./-]*") || branch.contains("..")
                || branch.contains("//") || branch.endsWith("/") || branch.endsWith(".")
                || java.util.Arrays.stream(branch.split("/")).anyMatch(s -> s.startsWith(".") || s.endsWith(".lock")))
            throw new IllegalArgumentException("Invalid branch name");
        outputPath(request.outputDirectory());
    }

    public static Path outputPath(String value) {
        if (value.indexOf('\\') >= 0 || value.indexOf(':') >= 0 || value.indexOf('\u0000') >= 0)
            throw new IllegalArgumentException("Invalid artifact directory");
        Path path = Path.of(value);
        if (path.isAbsolute() || path.toString().isBlank())
            throw new IllegalArgumentException("Artifact directory must be relative");
        for (Path part : path)
            if (part.toString().equals(".") || part.toString().equals("..") || part.toString().equals(".git"))
                throw new IllegalArgumentException("Invalid artifact directory");
        return path;
    }
}
