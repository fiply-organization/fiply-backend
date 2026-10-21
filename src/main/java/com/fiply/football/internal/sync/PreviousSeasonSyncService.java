package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.dto.player.PlayerStatisticsDto;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.gateway.FixtureApiClient;
import com.fiply.football.internal.gateway.PlayerStatisticsApiClient;
import com.fiply.football.internal.gateway.StandingApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class PreviousSeasonSyncService {

    private final FootballSyncProperties properties;
    private final SeasonRepository seasonRepository;
    private final StandingRepository standingRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final FixtureLineupRepository lineupRepository;
    private final FixtureRepository fixtureRepository;
    private final StandingApiClient standingApiClient;
    private final PlayerStatisticsApiClient playerStatisticsApiClient;
    private final FixtureApiClient fixtureApiClient;
    private final StandingSyncWriter standingWriter;
    private final PlayerStatisticsSyncWriter playerWriter;
    private final PreviousSeasonWriter previousSeasonWriter;
    private final FixtureSyncWriter fixtureWriter;

    @Scheduled(cron = "${football.sync.previous-season-cron:0 40 4 * * *}")
    @SchedulerLock(name = "football.previous-seasons", lockAtMostFor = "PT1H")
    public void syncPreviousSeasons() {
        LeagueSweep.run(properties, "Previous season sync", leagueApiId ->
                previousSeasonOf(leagueApiId).ifPresent(previous -> syncSeason(leagueApiId, previous)));
    }

    private Optional<Season> previousSeasonOf(long leagueApiId) {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                .flatMap(current -> seasonRepository
                        .findFirstByLeague_ApiIdAndYearLessThanOrderByYearDesc(leagueApiId, current.getYear()))
                .filter(previous -> !previous.isHistorySynced() || !fixtureRepository.existsBySeason(previous));
    }

    private void syncSeason(long leagueApiId, Season previous) {
        int year = previous.getYear();
        boolean historyMissing = !previous.isHistorySynced();
        if (historyMissing && previous.isCoversStandings() && !standingRepository.existsBySeason(previous)) {
            List<StandingsResponseDto.Standing> rows = standingApiClient.standingsByLeagueSeason(leagueApiId, year);
            if (rows.isEmpty()) {
                log.warn("Previous season {} of league apiId={}: no table yet, trying again tomorrow", year, leagueApiId);
                return;
            }
            standingWriter.upsertStandings(previous, rows);
        }
        if (historyMissing && previous.isCoversPlayers() && !playerStatisticRepository.existsBySeason(previous)) {
            List<PlayerStatisticsDto> players = playerStatisticsApiClient.playersByLeagueSeason(leagueApiId, year);
            if (players.isEmpty()) {
                log.warn("Previous season {} of league apiId={}: no player statistics yet, trying again tomorrow",
                        year, leagueApiId);
                return;
            }
            playerWriter.upsertPlayerStatistics(leagueApiId, previous, players);
            playerWriter.recalculateCleanSheets(previous);
        }
        List<FixtureDto> fixtures = fixtureApiClient.fixturesByLeagueSeason(leagueApiId, year);
        if (fixtures.isEmpty()) {
            log.warn("Previous season {} of league apiId={}: no fixtures came back, trying again tomorrow",
                    year, leagueApiId);
            return;
        }
        int recorded = recordFixtures(leagueApiId, fixtures);
        if (!historyMissing) {
            log.info("Previous season {} of league apiId={}: {} finished matches recorded", year, leagueApiId, recorded);
            return;
        }
        List<SeasonTeamResults.Result> results = SeasonTeamResults.of(fixtures);
        List<SeasonTeamResults.PlayedMatch> backlog = List.of();
        if (previous.isCoversLineups()) {
            Set<Long> alreadyCounted = lineupRepository.fixtureApiIdsWithLineups(previous);
            backlog = SeasonTeamResults.withLineups(fixtures).stream()
                    .filter(match -> !alreadyCounted.contains(match.fixtureApiId()))
                    .toList();
        }
        previousSeasonWriter.completeHistory(previous.getId(), results, backlog, previous.isCoversLineups());
        log.info("Previous season {} of league apiId={} recorded: {} teams, {} finished matches, "
                        + "{} matches queued for clean sheets",
                year, leagueApiId, results.size(), recorded, backlog.size());
    }

    private int recordFixtures(long leagueApiId, List<FixtureDto> fixtures) {
        int recorded = 0;
        for (FixtureDto dto : fixtures) {
            try {
                if (fixtureWriter.recordPastFixture(dto)) {
                    recorded++;
                }
            } catch (DataIntegrityViolationException | OptimisticLockingFailureException e) {
                log.warn("Previous season match apiId={} of league apiId={} could not be recorded, retrying tomorrow",
                        dto.fixture() == null ? null : dto.fixture().id(), leagueApiId);
            }
        }
        return recorded;
    }
}
