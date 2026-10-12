package com.fiply.predictions.internal.adapter;

import com.fiply.football.FixtureInfo;
import com.fiply.football.FixtureStatus;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.TeamInfo;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.game.CardsBucket;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class FootballFixtureAdapter implements FixturePort {

    private final FootballApi footballApi;

    @Override
    public Optional<FixtureView> find(long fixtureApiId) {
        return footballApi.fixture(fixtureApiId).map(this::toView);
    }

    @Override
    public Set<Long> squadPlayerApiIds(long fixtureApiId) {
        return footballApi.fixtureSquads(fixtureApiId).stream()
                .map(PlayerCandidate::apiId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public List<FixtureListItem> listFixtures(long leagueApiId, LocalDate date, ZoneId zone) {
        return footballApi.fixtures(leagueApiId, date, zone).stream()
                .map(this::toListItem)
                .toList();
    }

    @Override
    public List<FixtureListItem> listFixtures(LocalDate date, ZoneId zone) {
        return footballApi.fixtures(date, zone).stream()
                .map(this::toListItem)
                .toList();
    }

    @Override
    public List<FixtureListItem> listFixtures(YearMonth month, ZoneId zone) {
        return footballApi.fixtures(month, zone).stream()
                .map(this::toListItem)
                .toList();
    }

    @Override
    public Optional<FixtureOutcome> fixtureOutcome(long fixtureApiId) {
        return footballApi.fixture(fixtureApiId)
                .map(fixture -> new FixtureOutcome(fixture.leagueApiId(), fixture.goalsHome(), fixture.goalsAway(),
                        fixture.penaltyHome(), fixture.penaltyAway()));
    }

    @Override
    public Optional<MatchTruth> matchTruth(long fixtureApiId) {
        return footballApi.resultSnapshot(fixtureApiId)
                .map(snapshot -> new MatchTruth(
                        snapshot.goalsHome(),
                        snapshot.goalsAway(),
                        snapshot.scorerApiIds(),
                        snapshot.assistApiIds(),
                        CardsBucket.fromTotalCards(snapshot.totalCards())));
    }

    @Override
    public Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds) {
        return footballApi.playerNames(fixtureApiId, playerApiIds);
    }

    @Override
    public Map<Long, String> playerNames(Collection<Long> fixtureApiIds, Collection<Long> playerApiIds) {
        return footballApi.playerNames(fixtureApiIds, playerApiIds);
    }

    @Override
    public List<FixtureListItem> listFixtures(Collection<Long> apiIds) {
        return footballApi.fixtures(apiIds).stream()
                .map(this::toListItem)
                .toList();
    }

    private FixtureView toView(FixtureInfo fixture) {
        return new FixtureView(
                fixture.apiId(),
                fixture.leagueApiId(),
                fixture.seasonYear(),
                fixture.kickoffAt(),
                fixture.status() == FixtureStatus.UPCOMING,
                fixture.status() == FixtureStatus.POSTPONED
        );
    }

    @Override
    public List<FixtureListItem> listFinishedFixtures(long leagueApiId, int seasonYear, OffsetDateTime beforeKickoff,
                                                      Long beforeApiId, int limit) {
        return footballApi.finishedFixtures(leagueApiId, seasonYear, beforeKickoff, beforeApiId, limit).stream()
                .map(this::toListItem)
                .toList();
    }

    @Override
    public long countFinishedFixtures(long leagueApiId, int seasonYear) {
        return footballApi.countFinishedFixtures(leagueApiId, seasonYear);
    }

    private FixtureListItem toListItem(FixtureInfo fixture) {
        return new FixtureListItem(
                fixture.apiId(),
                fixture.leagueApiId(),
                fixture.kickoffAt(),
                fixture.matchDay(),
                toState(fixture.status()),
                fixture.elapsed(),
                toTeamRef(fixture.home()),
                toTeamRef(fixture.away()),
                fixture.goalsHome(),
                fixture.goalsAway(),
                fixture.round(),
                fixture.penaltyHome(),
                fixture.penaltyAway(),
                fixture.elapsedExtra(),
                fixture.livePeriod() == null ? null : fixture.livePeriod().name()
        );
    }

    private TeamRef toTeamRef(TeamInfo team) {
        return new TeamRef(team.apiId(), team.name(), team.code(), team.logo());
    }

    private FixtureState toState(FixtureStatus status) {
        return switch (status) {
            case UPCOMING -> FixtureState.UPCOMING;
            case LIVE -> FixtureState.LIVE;
            case FINISHED -> FixtureState.FINISHED;
            case ABANDONED -> FixtureState.ABANDONED;
            case CANCELLED -> FixtureState.CANCELLED;
            case POSTPONED -> FixtureState.POSTPONED;
        };
    }
}
