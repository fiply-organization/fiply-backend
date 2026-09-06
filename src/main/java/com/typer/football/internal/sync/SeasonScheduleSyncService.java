package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.fixture.FixtureDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.gateway.FixtureApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class SeasonScheduleSyncService {

    private final FootballSyncProperties properties;
    private final FixtureApiClient fixtureApiClient;
    private final SeasonRepository seasonRepository;
    private final FixtureSyncWriter writer;

    @Scheduled(cron = "${football.sync.season-schedule-cron:0 15 4 * * *}")
    public void syncSeasonSchedule() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Season schedule sync aborted due to rate limit at league apiId={}", leagueApiId);
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Season schedule sync failed for league apiId={}", leagueApiId, e);
            }
        }
    }

    private void syncLeague(long leagueApiId) {
        Optional<Season> season = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        if (season.isEmpty()) {
            log.warn("No current season for league apiId={}, skipping season schedule", leagueApiId);
            return;
        }
        List<FixtureDto> fixtures = fixtureApiClient.fixturesByLeagueSeason(leagueApiId, season.get().getYear());
        int written = 0;
        for (FixtureDto dto : fixtures) {
            if (dto.fixture() == null || dto.fixture().id() == null) {
                continue;
            }
            try {
                writer.upsertSchedule(dto);
                written++;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Season schedule hit a concurrent update for fixture apiId={}, retrying tomorrow",
                        dto.fixture().id());
            }
        }
        log.info("Season schedule for league apiId={} covered {} fixtures", leagueApiId, written);
    }
}
