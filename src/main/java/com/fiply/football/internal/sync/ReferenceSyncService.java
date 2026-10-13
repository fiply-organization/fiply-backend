package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.league.LeagueDto;
import com.fiply.football.internal.client.dto.league.SeasonDto;
import com.fiply.football.internal.client.dto.team.TeamDto;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.gateway.LeagueApiClient;
import com.fiply.football.internal.gateway.SquadApiClient;
import com.fiply.football.internal.gateway.TeamApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReferenceSyncService {

    private static final String REFERENCE_LOCK = "football.reference";

    private final FootballSyncProperties properties;
    private final LeagueApiClient leagueApiClient;
    private final TeamApiClient teamApiClient;
    private final SquadApiClient squadApiClient;
    private final SquadMemberRepository squadMemberRepository;
    private final ReferenceSyncWriter writer;
    private final LockProvider lockProvider;
    private final Clock clock;

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        syncLeagues(false);
    }

    @Scheduled(cron = "${football.sync.reference-cron:0 0 4 * * *}")
    @SchedulerLock(name = REFERENCE_LOCK, lockAtMostFor = "PT1H")
    public void scheduledSync() {
        syncAll();
    }

    public void syncAll() {
        syncLeagues(true);
    }

    @Async
    public void refreshSquadsNow() {
        Optional<SimpleLock> lock = lockProvider.lock(new LockConfiguration(clock.instant(), REFERENCE_LOCK,
                Duration.ofHours(1), Duration.ZERO));
        if (lock.isEmpty()) {
            log.info("Squad refresh skipped, a reference sync is already running");
            return;
        }
        try {
            log.info("Squad refresh requested by an admin");
            syncAll();
        } finally {
            lock.get().unlock();
        }
    }

    private void syncLeagues(boolean refreshKnownSquads) {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId, refreshKnownSquads);
            } catch (ApiFootballBackoffException e) {
                log.warn("Reference sync aborted at league apiId={}: {}", leagueApiId, e.getMessage());
                return;
            } catch (ApiFootballException | RestClientException e) {
                log.error("Reference sync failed for league apiId={}", leagueApiId, e);
            }
        }
    }

    private void syncLeague(long leagueApiId, boolean refreshKnownSquads) {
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
        int squadsFetched = 0;
        for (TeamDto team : teams) {
            if (team.team() == null || team.team().id() == null) {
                continue;
            }
            if (!refreshKnownSquads && squadMemberRepository.existsByTeam_ApiId(team.team().id())) {
                continue;
            }
            squadApiClient.squadByTeam(team.team().id()).ifPresent(writer::upsertSquad);
            squadsFetched++;
        }
        log.info("Reference sync completed for league apiId={} season={} squads={}",
                leagueApiId, seasonYear.get(), squadsFetched);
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
