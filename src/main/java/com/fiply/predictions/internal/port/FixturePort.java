package com.fiply.predictions.internal.port;


import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface FixturePort {

    Optional<FixtureView> find(long fixtureApiId);

    Set<Long> squadPlayerApiIds(long fixtureApiId);

    List<FixtureListItem> listFixtures(long leagueApiId, LocalDate date, ZoneId zone);

    List<FixtureListItem> listFixtures(LocalDate date, ZoneId zone);

    List<FixtureListItem> listFixtures(YearMonth month, ZoneId zone);

    List<FixtureListItem> listFixtures(Collection<Long> apiIds);

    List<FixtureListItem> listStartedFixtures(long leagueApiId, int seasonYear, OffsetDateTime beforeKickoff,
                                              Long beforeApiId, int limit);

    long countStartedFixtures(long leagueApiId, int seasonYear);

    Optional<FixtureOutcome> fixtureOutcome(long fixtureApiId);

    Optional<MatchTruth> matchTruth(long fixtureApiId);

    Map<Long, String> playerNames(long fixtureApiId, Collection<Long> playerApiIds);

    Map<Long, String> playerNames(Collection<Long> fixtureApiIds, Collection<Long> playerApiIds);

    record FixtureView(long apiId, long leagueApiId, int seasonYear, OffsetDateTime kickoffAt, boolean upcoming,
                       boolean postponed) {
    }

    record FixtureOutcome(long leagueApiId, Integer goalsHome, Integer goalsAway,
                          Integer penaltyHome, Integer penaltyAway) {
    }

    record MatchTruth(
            Integer goalsHome,
            Integer goalsAway,
            Set<Long> scorerApiIds,
            Set<Long> assistApiIds,
            boolean anyScorerGoal,
            boolean anyAssistedGoal,
            int totalCards
    ) {
    }

    enum FixtureState {
        UPCOMING, LIVE, FINISHED, ABANDONED, CANCELLED, POSTPONED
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
            Integer goalsAway,
            String round,
            Integer penaltyHome,
            Integer penaltyAway,
            Integer liveExtraMinute,
            String livePeriod
    ) {
    }
}
