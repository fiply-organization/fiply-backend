package com.fiply.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.health.actuate.endpoint.HealthDescriptor;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.contributor.Status;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Health", description = "Whether the API can serve requests, for uptime monitors outside the server.")
@SecurityRequirements
@RestController
@RequiredArgsConstructor
class PublicHealthController {

    static final String GROUP = "public";

    private final HealthEndpoint healthEndpoint;

    @Operation(summary = "Is the API up",
            description = "UP when the database and Redis both answer, DOWN otherwise. Only the overall status, "
                    + "never which part failed or why. Answers HEAD as well, for monitors that only send HEAD.")
    @ApiResponse(responseCode = "503", description = "The database or Redis does not answer; status is DOWN")
    @GetMapping("/api/health")
    ResponseEntity<PublicHealth> health() {
        HealthDescriptor health = healthEndpoint.healthForPath(GROUP);
        Status status = health == null ? Status.UNKNOWN : health.getStatus();
        return ResponseEntity.status(Status.UP.equals(status) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(new PublicHealth(Status.UP.equals(status) ? "UP" : "DOWN"));
    }

    record PublicHealth(String status) {
    }
}
