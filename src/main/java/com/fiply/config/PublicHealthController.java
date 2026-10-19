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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

@Tag(name = "Health", description = "Whether the API can serve requests, for uptime monitors outside the server.")
@SecurityRequirements
@RestController
@RequiredArgsConstructor
class PublicHealthController {

    static final String GROUP = "public";
    static final Duration REUSE_FOR = Duration.ofSeconds(10);

    private final HealthEndpoint healthEndpoint;
    private final Clock clock;
    private final AtomicReference<Check> lastCheck = new AtomicReference<>();

    @Operation(summary = "Is the API up",
            description = "UP when the database and Redis both answer, DOWN otherwise. Only the overall status, "
                    + "never which part failed or why. Answers HEAD as well, for monitors that only send HEAD. "
                    + "A result is reused for 10 seconds, so calling it often does not load the database.")
    @ApiResponse(responseCode = "503", description = "The database or Redis does not answer; status is DOWN")
    @GetMapping("/api/health")
    ResponseEntity<PublicHealth> health() {
        boolean up = isUp();
        return ResponseEntity.status(up ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE)
                .body(new PublicHealth(up ? "UP" : "DOWN"));
    }

    private boolean isUp() {
        Instant now = clock.instant();
        Check previous = lastCheck.get();
        if (previous != null && now.isBefore(previous.at().plus(REUSE_FOR))) {
            return previous.up();
        }
        HealthDescriptor health = healthEndpoint.healthForPath(GROUP);
        boolean up = health != null && Status.UP.equals(health.getStatus());
        lastCheck.set(new Check(up, now));
        return up;
    }

    record PublicHealth(String status) {
    }

    private record Check(boolean up, Instant at) {
    }
}
