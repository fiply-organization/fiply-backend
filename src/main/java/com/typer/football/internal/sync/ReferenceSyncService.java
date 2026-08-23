package com.typer.football.internal.sync;

import com.typer.football.internal.client.dto.league.LeagueDto;
import com.typer.football.internal.client.dto.league.SeasonDto;
import com.typer.football.internal.client.dto.team.TeamDto;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import com.typer.football.internal.gateway.LeagueApiClient;
import com.typer.football.internal.gateway.SquadApiClient;
import com.typer.football.internal.gateway.TeamApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReferenceSyncService {

    private final FootballSyncProperties properties;
    private final LeagueApiClient leagueApiClient;
    private final TeamApiClient teamApiClient;
    private final SquadApiClient squadApiClient;
    private final ReferenceSyncWriter writer;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        syncAll();
    }

    @Scheduled(cron = "0 0 4 * * *")
    public void scheduledSync() {
        syncAll();
    }

    public void syncAll() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballRateLimitException e) {
                log.warn("Reference sync aborted due to rate limit at league apiId={}", leagueApiId);
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Reference sync failed for league apiId={}", leagueApiId, e);
            }
        }
    }

    private void syncLeague(long leagueApiId) {
        Optional<LeagueDto> leagueDto = leagueApiClient.leagueById(leagueApiId);
        if (leagueDto.isEmpty()) {
            log.warn("League apiId={} not found in API-Football", leagueApiId);
            return;
        }
        writer.upsertLeagueWithSeasons(leagueDto.get());
        Optional<Integer> seasonYear = currentSeasonYear(leagueDto.get());
        if (seasonYear.isEmpty()) {
            log.warn("League apiId={} has no seasons, skipping teams sync", leagueApiId);
            return;
        }
        List<TeamDto> teams = teamApiClient.teamsByLeagueSeason(leagueApiId, seasonYear.get());
        writer.upsertTeams(teams);
        for (TeamDto team : teams) {
            if (team.team() == null || team.team().id() == null) {
                continue;
            }
            squadApiClient.squadByTeam(team.team().id()).ifPresent(writer::upsertSquad);
        }
        log.info("Reference sync completed for league apiId={} season={}", leagueApiId, seasonYear.get());
    }

    private Optional<Integer> currentSeasonYear(LeagueDto dto) {
        List<SeasonDto> seasons = dto.seasons() != null ? dto.seasons() : List.of();
        return seasons.stream()
                .filter(season -> Boolean.TRUE.equals(season.current()))
                .map(SeasonDto::year)
                .filter(Objects::nonNull)
                .findFirst()
                .or(() -> seasons.stream().map(SeasonDto::year).filter(Objects::nonNull).max(Comparator.naturalOrder()));
    }
}
