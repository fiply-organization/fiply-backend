package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.standing.StandingsResponseDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.gateway.StandingApiClient;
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
public class StandingSyncService {

    private final FootballSyncProperties properties;
    private final SeasonRepository seasonRepository;
    private final StandingApiClient standingApiClient;
    private final StandingSyncWriter writer;

    @Scheduled(fixedDelayString = "${football.sync.standings-interval:PT30M}", initialDelayString = "PT45S")
    public void syncStandings() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Standings sync aborted due to rate limit at league apiId={}", leagueApiId);
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Standings sync hit a concurrent update for league apiId={}, retrying on the next run", leagueApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Standings sync failed for league apiId={}", leagueApiId, e);
            }
        }
    }

    private void syncLeague(long leagueApiId) {
        Optional<Season> season = seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId);
        if (season.isEmpty()) {
            log.warn("League apiId={} has no current season, skipping standings sync", leagueApiId);
            return;
        }
        List<StandingsResponseDto.Standing> rows =
                standingApiClient.standingsByLeagueSeason(leagueApiId, season.get().getYear());
        if (rows.isEmpty()) {
            return;
        }
        writer.upsertStandings(season.get(), rows);
        log.info("Standings sync completed for league apiId={} rows={}", leagueApiId, rows.size());
    }
}
