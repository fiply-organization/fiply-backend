package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class FixtureWindowSyncService {

    private static final int WINDOW_DAYS_BACK = 1;
    private static final int WINDOW_DAYS_AHEAD = 7;
    private static final Duration SWEEP_INTERVAL = Duration.ofMinutes(15);
    private static final Duration QUIET_LEAGUE_INTERVAL = Duration.ofHours(1);
    private static final Duration IN_PLAY_BEFORE = Duration.ofHours(6);
    private static final Duration IN_PLAY_AHEAD = Duration.ofHours(24);

    private final FootballSyncProperties properties;
    private final FixtureApiClient fixtureApiClient;
    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final FixtureSyncWriter writer;
    private final SeasonProgress seasonProgress;
    private final Clock clock;
    private final Map<Long, OffsetDateTime> lastFetched = new HashMap<>();
    private OffsetDateTime previousSweep;

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT30S")
    @SchedulerLock(name = "football.fixture-window")
    public void syncWindow() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<Long> inPlay = fixtureRepository.findLeaguesInPlayAround(properties.leagueApiIds(),
                now.minus(IN_PLAY_BEFORE), now.plus(IN_PLAY_AHEAD), now.minus(properties.correctionWindow()));
        Map<Long, FixtureDto> fetched = new HashMap<>();
        for (Long leagueApiId : properties.leagueApiIds()) {
            if (!inPlay.contains(leagueApiId) && fetchedWithin(leagueApiId, now)) {
                continue;
            }
            try {
                fetched.putAll(fetchLeagueWindow(leagueApiId, now));
                lastFetched.put(leagueApiId, now);
            } catch (ApiFootballBackoffException e) {
                log.warn("Fixture window sync aborted at league apiId={}: {}", leagueApiId, e.getMessage());
                return;
            } catch (RuntimeException e) {
                log.error("Fixture window sync failed for league apiId={}", leagueApiId, e);
            }
        }
        try {
            Set<Long> finishedProcessed = applyWindow(fetched.values(), now);
            sweepCorrections(fetched, finishedProcessed, now);
        } catch (ApiFootballBackoffException e) {
            log.warn("Fixture window sync aborted while applying fixtures: {}", e.getMessage());
        }
    }

    private boolean fetchedWithin(long leagueApiId, OffsetDateTime now) {
        OffsetDateTime last = lastFetched.get(leagueApiId);
        return last != null && last.plus(QUIET_LEAGUE_INTERVAL).isAfter(now);
    }

    private Map<Long, FixtureDto> fetchLeagueWindow(long leagueApiId, OffsetDateTime now) {
        Optional<Season> season = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        if (season.isEmpty()) {
            log.warn("No current season for league apiId={}, skipping fixture window", leagueApiId);
            return Map.of();
        }
        if (seasonProgress.concluded(season.get())) {
            log.debug("League apiId={} season {} is over, skipping fixture window", leagueApiId, season.get().getYear());
            return Map.of();
        }
        LocalDate from = now.toLocalDate().minusDays(WINDOW_DAYS_BACK);
        LocalDate to = now.toLocalDate().plusDays(WINDOW_DAYS_AHEAD);
        List<FixtureDto> fixtures = fixtureApiClient.fixturesByLeagueSeasonRange(
                leagueApiId, season.get().getYear(), from, to);
        Map<Long, FixtureDto> byApiId = new HashMap<>();
        for (FixtureDto dto : fixtures) {
            if (dto.fixture() != null && dto.fixture().id() != null) {
                byApiId.put(dto.fixture().id(), dto);
            }
        }
        return byApiId;
    }

    private Set<Long> applyWindow(Collection<FixtureDto> dtos, OffsetDateTime now) {
        Set<Long> finishedProcessed = new HashSet<>();
        Set<Long> livePolled = livePolledAmong(dtos, now);
        for (FixtureDto dto : dtos) {
            if (unusable(dto)) {
                continue;
            }
            long apiId = dto.fixture().id();
            FixtureStatus status = FixtureStatus.fromShort(dto.fixture().status().shortStatus());
            try {
                if (status == FixtureStatus.FINISHED) {
                    if (alreadyAnnounced(apiId)) {
                        continue;
                    }
                    writer.applyFinished(dto, fixtureApiClient.eventsByFixture(apiId), now);
                    finishedProcessed.add(apiId);
                } else if (status == FixtureStatus.CANCELLED) {
                    writer.applyCancelled(dto);
                } else if (!livePolled.contains(apiId)) {
                    writer.upsertFixture(dto);
                }
            } catch (OptimisticLockingFailureException e) {
                log.warn("Fixture window apply hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
            } catch (ApiFootballBackoffException e) {
                throw e;
            } catch (RuntimeException e) {
                log.error("Fixture window apply failed for fixture apiId={}", apiId, e);
            }
        }
        return finishedProcessed;
    }

    private void sweepCorrections(Map<Long, FixtureDto> fetched, Set<Long> finishedProcessed, OffsetDateTime now) {
        OffsetDateTime threshold = now.minus(properties.correctionWindow());
        OffsetDateTime since = previousSweep != null ? previousSweep : now.minus(SWEEP_INTERVAL);
        previousSweep = now;
        List<Fixture> candidates = fixtureRepository
                .findByStatusAndFinishedAnnouncedAtAfter(FixtureStatus.FINISHED, threshold);
        for (Fixture candidate : candidates) {
            long apiId = candidate.getApiId();
            FixtureDto dto = fetched.get(apiId);
            if (dto == null || finishedProcessed.contains(apiId) || !worthLookingAgain(candidate, dto, since, now)) {
                continue;
            }
            try {
                writer.applyFinished(dto, fixtureApiClient.eventsByFixture(apiId), now);
            } catch (OptimisticLockingFailureException e) {
                log.warn("Correction sweep hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
            } catch (ApiFootballBackoffException e) {
                throw e;
            } catch (RuntimeException e) {
                log.error("Correction sweep failed for fixture apiId={}", apiId, e);
            }
        }
    }

    private boolean worthLookingAgain(Fixture fixture, FixtureDto dto, OffsetDateTime since, OffsetDateTime now) {
        OffsetDateTime halfway = fixture.getFinishedAnnouncedAt().plus(properties.correctionWindow().dividedBy(2));
        boolean lastLook = halfway.isAfter(since) && !halfway.isAfter(now);
        return lastLook || scoreMoved(fixture, dto);
    }

    private static boolean scoreMoved(Fixture fixture, FixtureDto dto) {
        GoalsDto goals = dto.goals();
        GoalsDto fulltime = dto.score() != null ? dto.score().fulltime() : null;
        GoalsDto penalty = dto.score() != null ? dto.score().penalty() : null;
        return differs(fixture.getGoalsHome(), fixture.getGoalsAway(), goals)
                || differs(fixture.getFulltimeHome(), fixture.getFulltimeAway(), fulltime)
                || differs(fixture.getPenaltyHome(), fixture.getPenaltyAway(), penalty);
    }

    private static boolean differs(Integer home, Integer away, GoalsDto reported) {
        return !Objects.equals(home, reported != null ? reported.home() : null)
                || !Objects.equals(away, reported != null ? reported.away() : null);
    }

    private static boolean unusable(FixtureDto dto) {
        return dto.fixture() == null || dto.fixture().id() == null
                || dto.fixture().status() == null || dto.fixture().status().shortStatus() == null;
    }

    private Set<Long> livePolledAmong(Collection<FixtureDto> dtos, OffsetDateTime now) {
        List<Long> apiIds = dtos.stream()
                .filter(dto -> !unusable(dto))
                .map(dto -> dto.fixture().id())
                .toList();
        if (apiIds.isEmpty()) {
            return Set.of();
        }
        return fixtureRepository.findLivePolledAmong(apiIds, FixtureStatus.LIVE, FixtureStatus.UPCOMING, now,
                now.minus(properties.livePollWindow()));
    }

    private boolean alreadyAnnounced(long fixtureApiId) {
        return fixtureRepository.findByApiId(fixtureApiId)
                .map(Fixture::finishAnnounced)
                .orElse(false);
    }
}
