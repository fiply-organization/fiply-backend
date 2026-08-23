package com.typer.predictions.internal.port;

import com.typer.shared.game.CardsBucket;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface FixturePort {

    Optional<FixtureView> find(long fixtureApiId);

    Set<Long> squadPlayerApiIds(long fixtureApiId);

    List<FixtureListItem> listFixtures(long leagueApiId, LocalDate date);

    List<FixtureListItem> listFixtures(LocalDate date);

    List<FixtureListItem> listFixtures(YearMonth month);

    Optional<FixtureOutcome> fixtureOutcome(long fixtureApiId);

    Optional<MatchTruth> matchTruth(long fixtureApiId);

    Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds);

    Map<Long, Long> leaguesOf(Collection<Long> fixtureApiIds);

    List<FixtureListItem> listFixturesNewestFirst(Collection<Long> apiIds, OffsetDateTime before,
                                                  Long beforeApiId, int limit);

    record FixtureView(long apiId, long leagueApiId, OffsetDateTime kickoffAt, boolean upcoming) {
    }

    record FixtureOutcome(long leagueApiId, Integer goalsHome, Integer goalsAway) {
    }

    record MatchTruth(
            Integer goalsHome,
            Integer goalsAway,
            Set<Long> scorerApiIds,
            Set<Long> assistApiIds,
            CardsBucket cardsBucket
    ) {
    }

    enum FixtureState {
        UPCOMING, LIVE, FINISHED, CANCELLED, POSTPONED
    }

    record TeamRef(long apiId, String name, String code, String logo) {
    }

    record FixtureListItem(
            long apiId,
            long leagueApiId,
            OffsetDateTime kickoffAt,
            LocalDate matchDay,
            FixtureState state,
            Integer liveMinute,
            TeamRef home,
            TeamRef away,
            Integer goalsHome,
            Integer goalsAway
    ) {
    }
}
