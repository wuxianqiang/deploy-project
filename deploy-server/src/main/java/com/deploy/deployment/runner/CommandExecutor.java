package com.deploy.deployment.runner;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public interface CommandExecutor {
    String run(List<String> arguments, Path directory, Map<String, String> env,
               Duration timeout, Consumer<String> output) throws Exception;
}
