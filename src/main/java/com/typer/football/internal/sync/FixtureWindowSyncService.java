package com.typer.football.internal.sync;

import com.typer.football.FixtureStatus;
import com.typer.football.internal.client.dto.fixture.FixtureDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.FixtureRepository;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class FixtureWindowSyncService {

    private static final int WINDOW_DAYS_BACK = 1;
    private static final int WINDOW_DAYS_AHEAD = 7;

    private final FootballSyncProperties properties;
    private final FixtureApiClient fixtureApiClient;
    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final FixtureSyncWriter writer;

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT30S")
    public void syncWindow() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        Map<Long, FixtureDto> fetched = new HashMap<>();
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                fetched.putAll(fetchLeagueWindow(leagueApiId, now));
            } catch (ApiFootballRateLimitException e) {
                log.warn("Fixture window sync aborted due to rate limit at league apiId={}", leagueApiId);
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Fixture window sync failed for league apiId={}", leagueApiId, e);
            }
        }
        try {
            Set<Long> finishedProcessed = applyWindow(fetched.values(), now);
            sweepCorrections(fetched, finishedProcessed, now);
        } catch (ApiFootballRateLimitException e) {
            log.warn("Fixture window sync aborted due to rate limit while applying fixtures");
        }
    }

    private Map<Long, FixtureDto> fetchLeagueWindow(long leagueApiId, OffsetDateTime now) {
        Optional<Season> season = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        if (season.isEmpty()) {
            log.warn("No current season for league apiId={}, skipping fixture window", leagueApiId);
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

    private Set<Long> applyWindow(Iterable<FixtureDto> dtos, OffsetDateTime now) {
        Set<Long> finishedProcessed = new HashSet<>();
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
                } else {
                    writer.upsertFixture(dto);
                }
            } catch (OptimisticLockingFailureException e) {
                log.warn("Fixture window apply hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
            } catch (ApiFootballRateLimitException e) {
                throw e;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Fixture window apply failed for fixture apiId={}", apiId, e);
            }
        }
        return finishedProcessed;
    }

    private void sweepCorrections(Map<Long, FixtureDto> fetched, Set<Long> finishedProcessed, OffsetDateTime now) {
        OffsetDateTime threshold = now.minus(properties.correctionWindow());
        List<Fixture> candidates = fixtureRepository
                .findByStatusAndFinishedAnnouncedAtAfter(FixtureStatus.FINISHED, threshold);
        for (Fixture candidate : candidates) {
            long apiId = candidate.getApiId();
            FixtureDto dto = fetched.get(apiId);
            if (dto == null || finishedProcessed.contains(apiId)) {
                continue;
            }
            try {
                writer.applyFinished(dto, fixtureApiClient.eventsByFixture(apiId), now);
            } catch (OptimisticLockingFailureException e) {
                log.warn("Correction sweep hit a concurrent update for fixture apiId={}, retrying on the next run", apiId);
            } catch (ApiFootballRateLimitException e) {
                throw e;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Correction sweep failed for fixture apiId={}", apiId, e);
            }
        }
    }

    private static boolean unusable(FixtureDto dto) {
        return dto.fixture() == null || dto.fixture().id() == null
                || dto.fixture().status() == null || dto.fixture().status().shortStatus() == null;
    }

    private boolean alreadyAnnounced(long fixtureApiId) {
        return fixtureRepository.findByApiId(fixtureApiId)
                .map(Fixture::finishAnnounced)
                .orElse(false);
    }
}
