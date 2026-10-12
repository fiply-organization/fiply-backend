package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.gateway.StandingApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
@Slf4j
public class StandingSyncService {

    private static final Duration SETTLING_WINDOW = Duration.ofHours(3);
    private static final Duration DAILY_REFRESH = Duration.ofDays(1);

    private final FootballSyncProperties properties;
    private final SeasonRepository seasonRepository;
    private final FixtureRepository fixtureRepository;
    private final StandingApiClient standingApiClient;
    private final StandingSyncWriter writer;
    private final Map<Long, OffsetDateTime> lastSynced = new ConcurrentHashMap<>();

    @Scheduled(fixedDelayString = "${football.sync.standings-interval:PT30M}", initialDelayString = "PT45S")
    @SchedulerLock(name = "football.standings")
    public void syncStandings() {
        if (!properties.isEnabled()) {
            return;
        }
        for (Long leagueApiId : properties.leagueApiIds()) {
            try {
                syncLeague(leagueApiId);
            } catch (ApiFootballBackoffException e) {
                log.warn("Standings sync aborted at league apiId={}: {}", leagueApiId, e.getMessage());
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
        if (!season.get().isCoversStandings()) {
            log.debug("League apiId={} declares no standings coverage, skipping", leagueApiId);
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        if (!tableMayHaveMoved(leagueApiId, season.get(), now)) {
            log.debug("League apiId={} has had no match since its last table, skipping", leagueApiId);
            return;
        }
        List<StandingsResponseDto.Standing> rows =
                standingApiClient.standingsByLeagueSeason(leagueApiId, season.get().getYear());
        lastSynced.put(leagueApiId, now);
        if (rows.isEmpty()) {
            return;
        }
        writer.upsertStandings(season.get(), rows);
        log.info("Standings sync completed for league apiId={} rows={}", leagueApiId, rows.size());
    }

    private boolean tableMayHaveMoved(long leagueApiId, Season season, OffsetDateTime now) {
        OffsetDateTime last = lastSynced.get(leagueApiId);
        return last == null
                || last.isBefore(now.minus(DAILY_REFRESH))
                || fixtureRepository.hasMatchMovingTheTable(season, now.minus(SETTLING_WINDOW));
    }
}
