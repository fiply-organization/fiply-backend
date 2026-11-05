package com.fiply.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.List;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequiredArgsConstructor
class AdminJobsController {

    private final JdbcTemplate jdbcTemplate;

    @Operation(summary = "Every scheduled job",
            description = "Each job that has run at least once, from its lock: when it last started, until when "
                    + "it holds the lock and on which instance. Football sync jobs can be started by hand through "
                    + "/api/admin/sync/jobs; the others only run on their schedule.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/jobs")
    List<JobView> jobs() {
        return jdbcTemplate.query("""
                        select name,
                               locked_at at time zone 'UTC' as locked_at,
                               lock_until at time zone 'UTC' as lock_until,
                               lock_until > timezone('UTC', now()) as running,
                               locked_by
                        from shedlock
                        order by name
                        """,
                (row, rowNum) -> new JobView(row.getString("name"), row.getBoolean("running"),
                        row.getObject("locked_at", OffsetDateTime.class),
                        row.getObject("lock_until", OffsetDateTime.class), row.getString("locked_by")));
    }

    @Schema(name = "AdminJob", description = "A scheduled job as its lock shows it.")
    record JobView(
            @Schema(description = "Lock name, module first", example = "groups.season-freeze") String name,
            @Schema(description = "True while the job holds its lock") boolean running,
            @Schema(description = "When it last started") OffsetDateTime lastStartedAt,
            @Schema(description = "Until when it holds or held the lock; a run never outlasts it")
            OffsetDateTime lockedUntil,
            @Schema(description = "The instance that last ran it") String lockedBy
    ) {
    }
}
