package com.fiply.football.internal.sync;

import com.fiply.shared.JobRuns;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.LockingTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
@Slf4j
public class SyncJobRunner {

    private static final Duration START_TIMEOUT = Duration.ofSeconds(30);

    private final ReferenceSyncService referenceSync;
    private final SeasonScheduleSyncService seasonScheduleSync;
    private final PlayerStatisticsSyncService playerStatisticsSync;
    private final PreviousSeasonSyncService previousSeasonSync;
    private final FixtureWindowSyncService fixtureWindowSync;
    private final StandingSyncService standingSync;
    private final LineupSyncService lineupSync;
    private final FixtureStatisticsSyncService fixtureStatisticsSync;
    private final FixturePredictionSyncService fixturePredictionSync;
    private final HeadToHeadSyncService headToHeadSync;
    private final TeamFormSyncService teamFormSync;
    private final LiveFixtureSyncService liveFixtureSync;
    private final UnannouncedResultBackfillService resultBackfill;
    private final MatchDetailsBackfillService matchDetailsBackfill;
    private final LineupKitBackfillService kitBackfill;
    private final CleanSheetBackfillService cleanSheetBackfill;
    private final MediaMirrorService mediaMirror;
    private final LockingTaskExecutor lockingTaskExecutor;
    private final Clock clock;
    private final JobRuns jobRuns;
    private final SimpleAsyncTaskExecutor executor;

    public SyncJobRunner(ReferenceSyncService referenceSync,
                         SeasonScheduleSyncService seasonScheduleSync,
                         PlayerStatisticsSyncService playerStatisticsSync,
                         PreviousSeasonSyncService previousSeasonSync,
                         FixtureWindowSyncService fixtureWindowSync,
                         StandingSyncService standingSync,
                         LineupSyncService lineupSync,
                         FixtureStatisticsSyncService fixtureStatisticsSync,
                         FixturePredictionSyncService fixturePredictionSync,
                         HeadToHeadSyncService headToHeadSync,
                         TeamFormSyncService teamFormSync,
                         LiveFixtureSyncService liveFixtureSync,
                         UnannouncedResultBackfillService resultBackfill,
                         MatchDetailsBackfillService matchDetailsBackfill,
                         LineupKitBackfillService kitBackfill,
                         CleanSheetBackfillService cleanSheetBackfill,
                         MediaMirrorService mediaMirror,
                         LockProvider lockProvider,
                         Clock clock,
                         JobRuns jobRuns) {
        this.referenceSync = referenceSync;
        this.seasonScheduleSync = seasonScheduleSync;
        this.playerStatisticsSync = playerStatisticsSync;
        this.previousSeasonSync = previousSeasonSync;
        this.fixtureWindowSync = fixtureWindowSync;
        this.standingSync = standingSync;
        this.lineupSync = lineupSync;
        this.fixtureStatisticsSync = fixtureStatisticsSync;
        this.fixturePredictionSync = fixturePredictionSync;
        this.headToHeadSync = headToHeadSync;
        this.teamFormSync = teamFormSync;
        this.liveFixtureSync = liveFixtureSync;
        this.resultBackfill = resultBackfill;
        this.matchDetailsBackfill = matchDetailsBackfill;
        this.kitBackfill = kitBackfill;
        this.cleanSheetBackfill = cleanSheetBackfill;
        this.mediaMirror = mediaMirror;
        this.lockingTaskExecutor = new DefaultLockingTaskExecutor(lockProvider);
        this.clock = clock;
        this.jobRuns = jobRuns;
        this.executor = new SimpleAsyncTaskExecutor("football-admin-sync-");
        this.executor.setVirtualThreads(true);
    }

    public Optional<BackfillLimits> defaultLimits(SyncJob job) {
        return Optional.ofNullable(switch (job) {
            case RESULT_BACKFILL -> resultBackfill.defaultLimits();
            case MATCH_DETAILS_BACKFILL -> matchDetailsBackfill.defaultLimits();
            case KIT_BACKFILL -> kitBackfill.defaultLimits();
            case CLEAN_SHEET_BACKFILL -> cleanSheetBackfill.defaultLimits();
            default -> null;
        });
    }

    public BackfillLimits start(SyncJob job, Integer batch, Integer reserve) {
        BackfillLimits limits = defaultLimits(job).map(defaults -> defaults.overriddenBy(batch, reserve)).orElse(null);
        Runnable task = taskOf(job, limits);
        CompletableFuture<Boolean> started = new CompletableFuture<>();
        executor.execute(() -> run(job, task, started));
        if (!awaitStart(job, started)) {
            throw new SyncJobBusyException(job);
        }
        return limits;
    }

    private Runnable taskOf(SyncJob job, BackfillLimits limits) {
        return switch (job) {
            case REFERENCE -> referenceSync::syncAll;
            case SEASON_SCHEDULE -> seasonScheduleSync::syncSeasonSchedule;
            case PLAYER_STATISTICS -> playerStatisticsSync::syncPlayerStatistics;
            case PREVIOUS_SEASONS -> previousSeasonSync::syncPreviousSeasons;
            case FIXTURE_WINDOW -> fixtureWindowSync::syncWindow;
            case STANDINGS -> standingSync::syncStandings;
            case LINEUPS -> lineupSync::syncLineups;
            case LINEUP_BACKFILL -> lineupSync::backfillMissedLineups;
            case FIXTURE_STATISTICS -> fixtureStatisticsSync::syncStatistics;
            case FIXTURE_PREDICTIONS -> fixturePredictionSync::syncPredictions;
            case HEAD_TO_HEAD -> headToHeadSync::syncHeadToHead;
            case TEAM_FORM -> teamFormSync::syncTeamForm;
            case STALE_SWEEP -> liveFixtureSync::sweepStaleFixtures;
            case RESULT_BACKFILL -> () -> resultBackfill.backfillUnannouncedResults(limits);
            case MATCH_DETAILS_BACKFILL -> () -> matchDetailsBackfill.backfillMatchDetails(limits);
            case KIT_BACKFILL -> () -> kitBackfill.backfillKits(limits);
            case CLEAN_SHEET_BACKFILL -> () -> cleanSheetBackfill.countPreviousSeasonCleanSheets(limits);
            case MEDIA_MIRROR -> mediaMirror::mirrorMissing;
        };
    }

    private void run(SyncJob job, Runnable task, CompletableFuture<Boolean> started) {
        LockConfiguration lock = new LockConfiguration(clock.instant(), job.lockName(), job.lockAtMostFor(),
                Duration.ZERO);
        try {
            LockingTaskExecutor.TaskResult<Boolean> result = lockingTaskExecutor.executeWithLock(() -> {
                started.complete(true);
                log.info("Sync job {} started by an admin", job.key());
                jobRuns.record(job.lockName(), task);
                return true;
            }, lock);
            if (result.wasExecuted()) {
                log.info("Sync job {} started by an admin finished", job.key());
            } else {
                started.complete(false);
            }
        } catch (Throwable e) {
            started.completeExceptionally(e);
            log.error("Sync job {} started by an admin failed", job.key(), e);
        }
    }

    private static boolean awaitStart(SyncJob job, CompletableFuture<Boolean> started) {
        try {
            return started.get(START_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while starting sync job " + job.key(), e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Could not tell whether sync job " + job.key() + " started", e);
        }
    }
}
