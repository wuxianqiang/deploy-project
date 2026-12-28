package com.deploy.deployment.api;

import com.deploy.deployment.executor.DeploymentService;
import com.deploy.deployment.store.DeploymentLog;
import com.deploy.deployment.store.DeploymentTask;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/deployments")
@RequiredArgsConstructor
@Validated
public class DeploymentController {
    private final DeploymentService service;
    public record Created(String taskId) {}

    @PostMapping
    public ResponseEntity<Created> create(@RequestBody @Valid DeploymentRequest request) {
        String id = service.create(request);
        return ResponseEntity.accepted().location(URI.create("/api/deployments/" + id)).body(new Created(id));
    }

    @GetMapping("/{id}")
    public DeploymentTask detail(@PathVariable String id) { return service.detail(id); }

    @GetMapping
    public List<DeploymentTask> list(@RequestParam(required=false) String projectKey,
                                     @RequestParam(required=false) String environment,
                                     @RequestParam(defaultValue="50") @Min(1) @Max(100) int limit) {
        return service.list(projectKey, environment, limit);
    }

    @GetMapping("/{id}/logs")
    public List<DeploymentLog> logs(@PathVariable String id,
            @RequestParam(defaultValue="0") @Min(0) long after,
            @RequestParam(defaultValue="100") @Min(1) @Max(200) int limit) {
        return service.logs(id, after, limit);
    }
}
