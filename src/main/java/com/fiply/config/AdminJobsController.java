package com.fiply.config;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminJobsController {

    private final JdbcTemplate jdbcTemplate;
    private final JobSchedule schedule;

    @Operation(summary = "Every scheduled job",
            description = "Each job that has run at least once, from its lock: when it last started, until when "
                    + "it holds the lock and on which instance, plus how its last finished run went and when the "
                    + "next one is due. A problem a job deals with by itself, like one "
                    + "competition skipped, is only in the logs. Football sync jobs can be started by hand through "
                    + "/api/admin/sync/jobs; the others only run on their schedule.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/jobs")
    List<JobView> jobs() {
        Map<String, Instant> nextStarts = schedule.nextStarts();
        return jdbcTemplate.query("""
                        select l.name,
                               locked_at at time zone 'UTC' as locked_at,
                               lock_until at time zone 'UTC' as lock_until,
                               lock_until > timezone('UTC', now()) as running,
                               locked_by,
                               r.finished_at, r.duration_ms, r.succeeded, r.last_failed_at, r.last_error
                        from shedlock l
                        left join job_runs r on r.name = l.name
                        order by l.name
                        """,
                (row, rowNum) -> new JobView(row.getString("name"), row.getBoolean("running"),
                        row.getObject("locked_at", OffsetDateTime.class),
                        row.getObject("lock_until", OffsetDateTime.class), row.getString("locked_by"),
                        nextStarts.get(row.getString("name")),
                        row.getObject("finished_at", OffsetDateTime.class),
                        row.getObject("duration_ms", Long.class),
                        row.getObject("succeeded", Boolean.class),
                        row.getObject("last_failed_at", OffsetDateTime.class),
                        row.getString("last_error")));
    }

    @Schema(name = "AdminJob", description = "A scheduled job as its lock shows it.")
    record JobView(
            @Schema(description = "Lock name, module first", example = "groups.season-freeze") String name,
            @Schema(description = "True while the job holds its lock") boolean running,
            @Schema(description = "When it last started") OffsetDateTime lastStartedAt,
            @Schema(description = "Until when it holds or held the lock; a run never outlasts it")
            OffsetDateTime lockedUntil,
            @Schema(description = "The instance that last ran it") String lockedBy,
            @Schema(description = "When this instance starts it next; null when the job is off or running now")
            @Nullable Instant nextStartAt,
            @Schema(description = "When the last recorded run ended; this and the fields below are null until one is "
                    + "recorded") @Nullable OffsetDateTime lastFinishedAt,
            @Schema(description = "How long that run took, in milliseconds", example = "1840")
            @Nullable Long lastDurationMs,
            @Schema(description = "False when that run ended with an error") @Nullable Boolean lastSucceeded,
            @Schema(description = "When a run last ended with an error, however many went well since")
            @Nullable OffsetDateTime lastFailedAt,
            @Schema(description = "That error, shortened, without addresses and tokens") @Nullable String lastError
    ) {
    }
}
