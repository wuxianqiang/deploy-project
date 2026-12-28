package com.deploy.deployment.storage;

import com.deploy.deployment.config.DeploymentProperties;
import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.runner.RepositoryPolicy;
import java.nio.file.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ArtifactPackager {
    private final DeploymentProperties properties;

    public Path pack(DeploymentContext context) throws Exception {
        Path source = context.repositoryDirectory();
        Path root = source;
        if (Files.isSymbolicLink(source)) throw new IllegalArgumentException("Symbolic link in source directory");
        for (Path segment : RepositoryPolicy.outputPath(context.getRequest().outputDirectory())) {
            root = root.resolve(segment);
            if (Files.isSymbolicLink(root)) throw new IllegalArgumentException("Symbolic link in output directory");
        }
        if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("Build output directory does not exist");
        if (!Files.isRegularFile(root.resolve("index.html"), LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("Build output must contain index.html");
        Path archive = context.getWorkspace().resolve("artifact.zip");
        long total = 0;
        int entries = 0;
        byte[] buffer = new byte[8192];
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive, StandardOpenOption.CREATE_NEW));
             var paths = Files.walk(root)) {
            var iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                if (++entries > 100_000) throw new IllegalArgumentException("Too many artifact entries");
                if (Files.isSymbolicLink(file)) throw new IllegalArgumentException("Symbolic links in artifact are forbidden");
                if (Files.isDirectory(file, LinkOption.NOFOLLOW_LINKS)) continue;
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))
                    throw new IllegalArgumentException("Non-regular artifact file");
                String name = root.relativize(file).toString();
                if (name.contains("\\")) throw new IllegalArgumentException("Invalid archive entry");
                zip.putNextEntry(new ZipEntry(name));
                try (var in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                    for (int read; (read = in.read(buffer)) != -1;) {
                        total += read;
                        if (total > properties.maxArtifactBytes())
                            throw new IllegalArgumentException("Artifact size limit exceeded");
                        zip.write(buffer, 0, read);
                    }
                }
                zip.closeEntry();
            }
        } catch (Exception e) {
            Files.deleteIfExists(archive);
            throw e;
        }
        return archive;
    }
}
