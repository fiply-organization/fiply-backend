package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamFormSync;
import com.fiply.football.internal.domain.TeamFormSyncRepository;
import com.fiply.football.internal.gateway.TeamFormApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class TeamFormSyncService {

    static final Duration LOOKAHEAD = Duration.ofDays(7);
    static final Duration REFRESH_AFTER = Duration.ofDays(1);
    static final Duration COMPLETE_SPAN = Duration.ofDays(40);
    static final int FORM_MATCHES = 5;
    static final int PROVIDER_LAST = 10;
    private static final Set<FixtureStatus> PENDING_STATUSES = Set.of(FixtureStatus.UPCOMING);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final TeamFormSyncRepository syncRepository;
    private final TeamFormApiClient teamFormApiClient;
    private final TeamFormSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.team-form-interval:PT30M}", initialDelayString = "PT5M")
    @SchedulerLock(name = "football.team-form")
    public void syncTeamForm() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<Long, NextMatch> teams = new LinkedHashMap<>();
        for (Fixture fixture : fixtureRepository.findHeadToHeadCandidates(now, now.plus(LOOKAHEAD), PENDING_STATUSES)) {
            teams.putIfAbsent(fixture.getHomeTeam().getApiId(), new NextMatch(fixture.getHomeTeam(), fixture.getKickoffAt()));
            teams.putIfAbsent(fixture.getAwayTeam().getApiId(), new NextMatch(fixture.getAwayTeam(), fixture.getKickoffAt()));
        }
        OffsetDateTime freshSince = now.minus(REFRESH_AFTER);
        for (NextMatch next : teams.values()) {
            long teamApiId = next.team().getApiId();
            boolean fresh = syncRepository.findByTeamApiId(teamApiId)
                    .map(TeamFormSync::getSyncedAt)
                    .filter(syncedAt -> syncedAt.isAfter(freshSince))
                    .isPresent();
            if (fresh || ownMatchesSuffice(next)) {
                continue;
            }
            try {
                writer.replaceMatches(teamApiId, teamFormApiClient.lastMatches(teamApiId, PROVIDER_LAST), now);
            } catch (ApiFootballBackoffException e) {
                log.warn("Team form sync aborted at team apiId={}: {}", teamApiId, e.getMessage());
                return;
            } catch (DataIntegrityViolationException e) {
                log.warn("Team form sync hit a concurrent write for team apiId={}, retrying on the next run", teamApiId);
            } catch (ApiFootballException | RestClientException e) {
                log.error("Team form sync failed for team apiId={}", teamApiId, e);
            }
        }
    }

    private boolean ownMatchesSuffice(NextMatch next) {
        List<Fixture> own = fixtureRepository.findRecentByTeam(
                next.team(), FixtureStatus.FINISHED, next.kickoffAt(), Limit.of(FORM_MATCHES));
        return own.size() >= FORM_MATCHES
                && own.getLast().getKickoffAt().isAfter(next.kickoffAt().minus(COMPLETE_SPAN));
    }

    private record NextMatch(Team team, OffsetDateTime kickoffAt) {
    }
}
