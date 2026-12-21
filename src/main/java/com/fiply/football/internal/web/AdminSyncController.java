package com.fiply.football.internal.web;

import com.fiply.football.internal.client.config.ApiFootballQuota;
import com.fiply.football.internal.sync.BackfillLimits;
import com.fiply.football.internal.sync.ReferenceSyncService;
import com.fiply.football.internal.sync.SyncJob;
import com.fiply.football.internal.sync.SyncJobLocks;
import com.fiply.football.internal.sync.SyncJobRunner;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/sync")
@RequiredArgsConstructor
class AdminSyncController {

    private final ReferenceSyncService referenceSyncService;
    private final SyncJobRunner syncJobRunner;
    private final SyncJobLocks syncJobLocks;
    private final ApiFootballQuota quota;
    private final AdminActions adminActions;

    @Operation(summary = "Refresh every squad now",
            description = "Starts the nightly reference sync straight away: competitions, teams and the squad of "
                    + "every team, one provider request per team. It runs in the background and takes minutes, "
                    + "so the answer only says it started. When a reference sync is already running, nightly or "
                    + "asked for earlier, this one is skipped rather than run twice.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Refresh started in the background"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PostMapping("/squads")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void refreshSquads() {
        referenceSyncService.refreshSquadsNow();
        adminActions.record("RUN_SYNC_JOB", "SYNC_JOB", "squads", null);
    }

    @Operation(summary = "API-Football request quota",
            description = "What the provider said about the plan's limits in the last answer this instance got. "
                    + "The backfills keep `reserve` requests of the day for live play, so a backfill runs only "
                    + "while dayRemaining is above its reserve. Every field is null until the instance has "
                    + "asked the provider anything since it started. The day resets at 00:00 UTC.")
    @ApiResponses(@ApiResponse(responseCode = "403", description = "The caller is not an admin"))
    @GetMapping("/quota")
    QuotaView quota() {
        return quota.latest()
                .map(snapshot -> new QuotaView(snapshot.dayRemaining(), snapshot.dayLimit(),
                        snapshot.minuteRemaining(), snapshot.minuteLimit(), snapshot.observedAt()))
                .orElse(new QuotaView(null, null, null, null, null));
    }

    @Operation(summary = "Football sync jobs",
            description = "Every scheduled football job an admin can start by hand, whether it is running now "
                    + "(on any instance) and when it last started, nightly or by hand. Backfills also show the "
                    + "batch and reserve they run with when nobody overrides them.")
    @ApiResponses(@ApiResponse(responseCode = "403", description = "The caller is not an admin"))
    @GetMapping("/jobs")
    List<SyncJobView> jobs() {
        Map<String, SyncJobLocks.LockState> locks = syncJobLocks.byLockName();
        return Arrays.stream(SyncJob.values())
                .map(job -> {
                    SyncJobLocks.LockState lock = locks.get(job.lockName());
                    return new SyncJobView(job.key(), job.description(),
                            lock != null && lock.running(),
                            lock == null ? null : lock.lastStartedAt(),
                            syncJobRunner.defaultLimits(job).map(LimitsView::of).orElse(null));
                })
                .toList();
    }

    @Operation(summary = "Start a football sync job now",
            description = "Runs the job in the background under the same lock as its schedule, so it never runs "
                    + "twice at once, here or on another instance. The answer comes once the lock is taken and "
                    + "says only that the job started; its outcome is in the logs and in GET /jobs. A backfill "
                    + "takes an optional `batch` and `reserve` for this run alone, e.g. a lower reserve to spend "
                    + "the day's spare requests now; other jobs take neither. The schedule is not moved.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Job started in the background"),
            @ApiResponse(responseCode = "400", description = "Limits out of range, or limits for a job that takes none"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such job"),
            @ApiResponse(responseCode = "409", description = "The job is already running")
    })
    @PostMapping("/jobs/{job}/runs")
    @ResponseStatus(HttpStatus.ACCEPTED)
    SyncRunView run(@Parameter(description = "Job key from GET /jobs", example = "kit-backfill")
                    @PathVariable String job,
                    @Valid @RequestBody(required = false) SyncRunRequest request) {
        SyncJob syncJob = SyncJob.byKey(job).orElseThrow(() -> new SyncJobNotFoundException(job));
        Integer batch = request == null ? null : request.batch();
        Integer reserve = request == null ? null : request.reserve();
        if (!syncJob.backfill() && (batch != null || reserve != null)) {
            throw new SyncJobTakesNoLimitsException(syncJob);
        }
        BackfillLimits limits = syncJobRunner.start(syncJob, batch, reserve);
        adminActions.record("RUN_SYNC_JOB", "SYNC_JOB", syncJob.key(),
                limits == null ? null : "batch " + limits.batch() + ", reserve " + limits.reserve());
        return new SyncRunView(syncJob.key(), limits == null ? null : LimitsView.of(limits));
    }

    @Schema(description = "API-Football plan limits as of the provider's last answer; all null before the first one.")
    record QuotaView(
            @Schema(description = "Requests left today", example = "4870") @Nullable Integer dayRemaining,
            @Schema(description = "Requests per day on the plan", example = "7500") @Nullable Integer dayLimit,
            @Schema(description = "Requests left this minute", example = "295") @Nullable Integer minuteRemaining,
            @Schema(description = "Requests per minute on the plan", example = "300") @Nullable Integer minuteLimit,
            @Schema(description = "When the provider's answer carrying these numbers came in") @Nullable Instant observedAt
    ) {
    }

    @Schema(description = "A football sync job an admin can start by hand.")
    record SyncJobView(
            @Schema(description = "Key to start it with", example = "kit-backfill") String job,
            String description,
            @Schema(description = "Running now, on any instance") boolean running,
            @Schema(description = "Last start, scheduled or by hand; null when it never ran") @Nullable OffsetDateTime lastStartedAt,
            @Schema(description = "Default limits of a backfill; null for any other job") @Nullable LimitsView limits
    ) {
    }

    @Schema(description = "How much a backfill takes on in one run.")
    record LimitsView(
            @Schema(description = "Most matches looked up in one run", example = "2000") int batch,
            @Schema(description = "Requests of the day left untouched for live play", example = "5000") int reserve
    ) {
        static LimitsView of(BackfillLimits limits) {
            return new LimitsView(limits.batch(), limits.reserve());
        }
    }

    @Schema(description = "Limits for this run of a backfill; a field left out keeps the configured value.")
    record SyncRunRequest(
            @Schema(description = "Most matches to look up in this run", example = "2000")
            @Min(1) @Max(20000) Integer batch,
            @Schema(description = "Requests of the day to leave untouched for live play", example = "1000")
            @Min(0) @Max(100000) Integer reserve
    ) {
    }

    @Schema(description = "A job started in the background.")
    record SyncRunView(
            @Schema(example = "kit-backfill") String job,
            @Schema(description = "Limits this run uses; null for a job that is not a backfill") @Nullable LimitsView limits
    ) {
    }
}
