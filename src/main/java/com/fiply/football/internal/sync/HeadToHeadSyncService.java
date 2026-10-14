package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.HeadToHeadPair;
import com.fiply.football.internal.domain.HeadToHeadPairRepository;
import com.fiply.football.internal.domain.TeamPair;
import com.fiply.football.internal.gateway.HeadToHeadApiClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class HeadToHeadSyncService {

    static final Duration LOOKAHEAD = Duration.ofHours(48);
    static final Duration REFRESH_AFTER = Duration.ofDays(7);
    static final int PROVIDER_LAST = 10;
    private static final Set<FixtureStatus> PENDING_STATUSES = Set.of(FixtureStatus.UPCOMING);

    private final FootballSyncProperties properties;
    private final FixtureRepository fixtureRepository;
    private final HeadToHeadPairRepository pairRepository;
    private final HeadToHeadApiClient headToHeadApiClient;
    private final HeadToHeadSyncWriter writer;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${football.sync.head-to-head-interval:PT30M}", initialDelayString = "PT4M")
    @SchedulerLock(name = "football.head-to-head")
    public void syncHeadToHead() {
        if (!properties.isEnabled()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<TeamPair> pairs = new LinkedHashSet<>();
        fixtureRepository.findHeadToHeadCandidates(now, now.plus(LOOKAHEAD), PENDING_STATUSES).stream()
                .filter(fixture -> !Objects.equals(fixture.getHomeTeam().getApiId(), fixture.getAwayTeam().getApiId()))
                .map(fixture -> TeamPair.of(fixture.getHomeTeam().getApiId(), fixture.getAwayTeam().getApiId()))
                .forEach(pairs::add);
        OffsetDateTime freshSince = now.minus(REFRESH_AFTER);
        for (TeamPair teams : pairs) {
            boolean fresh = pairRepository.findByTeams(teams)
                    .map(HeadToHeadPair::getSyncedAt)
                    .filter(syncedAt -> syncedAt.isAfter(freshSince))
                    .isPresent();
            if (fresh) {
                continue;
            }
            try {
                writer.replaceMeetings(teams, headToHeadApiClient.lastMeetings(teams, PROVIDER_LAST), now);
            } catch (ApiFootballBackoffException e) {
                log.warn("Head to head sync aborted at pair {}: {}", teams.providerKey(), e.getMessage());
                return;
            } catch (DataIntegrityViolationException e) {
                log.warn("Head to head sync hit a concurrent write for pair {}, retrying on the next run",
                        teams.providerKey());
            } catch (ApiFootballException | RestClientException e) {
                log.error("Head to head sync failed for pair {}", teams.providerKey(), e);
            }
        }
    }
}
