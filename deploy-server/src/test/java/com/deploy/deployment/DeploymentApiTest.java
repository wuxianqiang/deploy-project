package com.deploy.deployment;

import com.deploy.deployment.context.DeploymentContext;
import com.deploy.deployment.runner.DockerRunner;
import com.deploy.deployment.runner.GitRunner;
import com.deploy.deployment.storage.ArtifactStorage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.time.Duration;
import java.util.function.Consumer;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:deployment;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=", "deploy.workers=1"
})
@AutoConfigureMockMvc
class DeploymentApiTest {
    private static final Path WORKSPACE = tempRoot();
    private static final String SHA = "a".repeat(40);
    private static final String REQUEST = """
        {"projectKey":"demo","environment":"test","repository":"git@github.com:demo/frontend.git",
         "branch":"main","installCommand":"npm ci","buildCommand":"npm run build","outputDirectory":"dist"}
        """;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockBean GitRunner git;
    @MockBean DockerRunner docker;
    @MockBean ArtifactStorage storage;

    @DynamicPropertySource
    static void workspace(DynamicPropertyRegistry registry) {
        registry.add("deploy.workspace-root", WORKSPACE::toString);
    }

    private static Path tempRoot() {
        try { return Files.createTempDirectory("deployment-api-"); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() throws Exception {
        when(git.cloneRepository(any(), any())).thenAnswer(call -> {
            DeploymentContext context = call.getArgument(0);
            Files.createDirectory(context.repositoryDirectory());
            Consumer<String> log = call.getArgument(1);
            log.accept("clone succeeded");
            return SHA;
        });
        doAnswer(call -> {
            DeploymentContext context = call.getArgument(0);
            String step = call.getArgument(1);
            Consumer<String> log = call.getArgument(3);
            log.accept(step + " stdout");
            if (step.equals("BUILD")) {
                Path dir = Files.createDirectory(context.repositoryDirectory().resolve("dist"));
                Files.writeString(dir.resolve("index.html"), "<html>ok</html>");
                Files.writeString(dir.resolve("app.js"), "console.log('ok')");
            }
            return null;
        }).when(docker).run(any(), anyString(), anyString(), any());
        when(storage.upload(any(), anyString())).thenAnswer(call -> {
            Path archive = call.getArgument(0);
            try (ZipFile zip = new ZipFile(archive.toFile())) {
                assertThat(zip.getEntry("index.html")).isNotNull();
                assertThat(zip.getEntry("app.js")).isNotNull();
            }
            return call.getArgument(1, String.class);
        });
    }

    @Test
    void createsTaskBuildsArtifactAndExposesLogs() throws Exception {
        String id = submit(REQUEST);
        JsonNode task = awaitTerminal(id);
        assertThat(task.path("status").asText()).isEqualTo("SUCCESS");
        assertThat(task.path("commitSha").asText()).isEqualTo(SHA);
        assertThat(task.path("artifactKey").asText()).isEqualTo("projects/demo/test/" + id + "/artifact.zip");
        verify(docker).run(any(), eq("INSTALL"), eq("npm ci"), any());
        verify(docker).run(any(), eq("BUILD"), eq("npm run build"), any());
        verify(storage).upload(any(), contains(id));
        var logs = json.readTree(mvc.perform(get("/api/deployments/{id}/logs", id))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(logs.size()).isGreaterThan(4);
        long last = logs.get(0).path("id").asLong();
        mvc.perform(get("/api/deployments/{id}/logs?after=" + last + "&limit=1", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(org.hamcrest.Matchers.greaterThan((int)last)));
        mvc.perform(get("/api/deployments?projectKey=demo&environment=test"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test
    void failedBuildStopsPipelineAndPersistsError() throws Exception {
        doThrow(new IllegalStateException("build exit 7")).when(docker).run(any(), eq("BUILD"), anyString(), any());
        String id = submit(REQUEST);
        JsonNode task = awaitTerminal(id);
        assertThat(task.path("status").asText()).isEqualTo("FAILED");
        assertThat(task.path("currentStep").asText()).isEqualTo("BUILD");
        assertThat(task.path("errorMessage").asText()).contains("build exit 7");
        verifyNoInteractions(storage);
    }

    @Test
    void rejectsHttpRepoAndTraversalBeforeEnqueuing() throws Exception {
        mvc.perform(post("/api/deployments").contentType("application/json")
                .content(REQUEST.replace("git@github.com:demo/frontend.git", "https://github.com/demo/frontend.git")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/deployments").contentType("application/json")
                .content(REQUEST.replace("\"dist\"", "\"../outside\"")))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/deployments/unknown")).andExpect(status().isNotFound());
        verifyNoInteractions(git, docker, storage);
    }

    private String submit(String request) throws Exception {
        var response = mvc.perform(post("/api/deployments").contentType("application/json").content(request))
                .andExpect(status().isAccepted()).andExpect(header().exists("Location")).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).path("taskId").asText();
    }

    private JsonNode awaitTerminal(String id) throws Exception {
        long until = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < until) {
            var task = json.readTree(mvc.perform(get("/api/deployments/{id}", id))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            if ("SUCCESS".equals(task.path("status").asText()) || "FAILED".equals(task.path("status").asText()))
                return task;
            Thread.sleep(50);
        }
        throw new AssertionError("Deployment did not reach terminal status");
    }
}
