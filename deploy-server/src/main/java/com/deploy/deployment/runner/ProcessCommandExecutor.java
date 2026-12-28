package com.deploy.deployment.runner;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** 参数列表直接交给操作系统；持续消费 stdout/stderr，避免管道阻塞。 */
@Component
public class ProcessCommandExecutor implements CommandExecutor {
    private static final int MAX_LOG_CHARS = 1_000_000;
    private static final int MAX_LINE_CHARS = 4000;

    @Override
    public String run(List<String> arguments, Path directory, Map<String,String> env,
                      Duration timeout, Consumer<String> output) throws Exception {
        var builder = new ProcessBuilder(arguments).directory(directory.toFile()).redirectErrorStream(true);
        builder.environment().putAll(env);
        Process process = builder.start();
        process.getOutputStream().close();
        var reader = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "deploy-command-output");
            t.setDaemon(true);
            return t;
        });
        Future<String> result = reader.submit(() -> consume(process, output));
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS))
                throw new TimeoutException(arguments.get(0) + " timed out");
            String text = result.get(15, TimeUnit.SECONDS);
            if (process.exitValue() != 0)
                throw new IllegalStateException(arguments.get(0) + " exited with code " + process.exitValue());
            return text;
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            result.cancel(true);
            reader.shutdownNow();
            try { process.getInputStream().close(); } catch (Exception ignored) {}
        }
    }

    private String consume(Process process, Consumer<String> output) throws Exception {
        StringBuilder captured = new StringBuilder();
        StringBuilder line = new StringBuilder();
        int emitted = 0;
        boolean truncated = false;
        try (var input = new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)) {
            char[] buffer = new char[4096];
            for (int count; (count = input.read(buffer)) != -1;) {
                for (int i = 0; i < count; i++) {
                    char c = buffer[i];
                    if (captured.length() < MAX_LOG_CHARS) captured.append(c);
                    if (emitted >= MAX_LOG_CHARS) {
                        if (!truncated) {
                            output.accept("[output truncated; command continues]");
                            truncated = true;
                        }
                        continue;
                    }
                    emitted++;
                    if (c != '\n' && c != '\r') line.append(c);
                    if (c == '\n' || c == '\r' || line.length() >= MAX_LINE_CHARS) {
                        if (!line.isEmpty()) output.accept(line.toString());
                        line.setLength(0);
                    }
                }
            }
            if (!line.isEmpty()) output.accept(line.toString());
        } catch (Exception e) {
            process.destroyForcibly();
            throw e;
        }
        return captured.toString();
    }
}
