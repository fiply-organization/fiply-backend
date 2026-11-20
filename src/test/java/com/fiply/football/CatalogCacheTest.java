package com.fiply.football;

import com.fiply.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.BeanFactoryCacheOperationSourceAdvisor;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.transaction.interceptor.BeanFactoryTransactionAttributeSourceAdvisor;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class CatalogCacheTest {

    @Autowired
    CacheManager cacheManager;

    @Autowired
    FootballApi footballApi;

    @Test
    void everyCatalogReadHasItsOwnCache() {
        assertThat(cacheManager.getCacheNames())
                .as("a cache the configuration forgot would be created on the fly with the default "
                        + "serializer, which cannot write our records")
                .contains("catalog-fixture-squads", "catalog-fixture-lineups", "catalog-fixture-statistics",
                        "catalog-fixture-form", "catalog-competition-leaders", "catalog-competition-standings",
                        "catalog-competition-bracket", "catalog-fixture-day", "catalog-fixture-month",
                        "catalog-competitions");
    }

    @Test
    void aCacheHitIsAnsweredBeforeATransactionTakesAConnection() {
        List<Class<?>> advice = Arrays.stream(((Advised) footballApi).getAdvisors())
                .<Class<?>>map(Object::getClass)
                .filter(type -> type == BeanFactoryCacheOperationSourceAdvisor.class
                        || type == BeanFactoryTransactionAttributeSourceAdvisor.class)
                .toList();

        assertThat(advice).as("the cache wraps the transaction, so a hit never borrows from the pool")
                .containsExactly(BeanFactoryCacheOperationSourceAdvisor.class,
                        BeanFactoryTransactionAttributeSourceAdvisor.class);
    }

    @Test
    void theBracketSurvivesTheRoundTrip() {
        BracketLeg firstLeg = new BracketLeg(555L, 2001L, 2002L,
                OffsetDateTime.parse("2026-04-28T19:00:00Z"), FixtureStatus.FINISHED, 1, 1, null, null, null, null);
        BracketLeg secondLeg = new BracketLeg(556L, 2002L, 2001L,
                OffsetDateTime.parse("2026-05-05T19:00:00Z"), FixtureStatus.FINISHED, 1, 1, 3, 4, null, null);
        BracketTie tie = new BracketTie(555L,
                new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null),
                new TeamInfo(2002L, "Real Madrid", "RMA", "logo", null),
                2, 2, 4, 3, 2001L,
                List.of(firstLeg, secondLeg),
                List.of(444L, 445L));
        BracketView bracket = new BracketView(2L, 2026, "26/27",
                List.of(new BracketRound(KnockoutRound.SEMI_FINALS, "Semi-finals", 0, List.of(tie))));

        assertThat(roundTrip("catalog-competition-bracket", bracket))
                .as("nested lists of records are exactly what a generic serializer mangles")
                .isEqualTo(bracket);
    }

    @Test
    void competitionsSurviveTheRoundTrip() {
        List<CompetitionInfo> competitions = List.of(
                new CompetitionInfo(106L, "Ekstraklasa", "League", "logo", "Poland", "flag", 2026, "26/27", true, true,
                        false, false, new SeasonProgress(0.4, 14, 34, null, null, LocalDate.parse("2026-07-18"),
                        LocalDate.parse("2027-05-23")), 2025, "25/26", false),
                new CompetitionInfo(1L, "World Cup", "Cup", null, "World", null, null, null, false, false, false, true,
                        null, null, null, true));

        assertThat(roundTrip("catalog-competitions", competitions)).isEqualTo(competitions);
    }

    @Test
    void squadsSurviveTheRoundTrip() {
        List<PlayerCandidate> squad = List.of(
                new PlayerCandidate(7001L, "R. Lewandowski", "Attacker", 9, "photo", 2001L, 26, 7, 0, "26/27", null, null,
                        new FixtureLineups.Kit(new FixtureLineups.KitColors("#DA291C", null, "#DA291C"), null)),
                new PlayerCandidate(7002L, "Unknown Reserve", null, null, null, 2001L, null, null, 0, "26/27", null, null, null));

        assertThat(roundTrip("catalog-fixture-squads", squad))
                .as("a player the provider reported nothing about keeps his nulls, he does not come back as zero")
                .isEqualTo(squad);
    }

    @Test
    void leaderboardsSurviveTheRoundTrip() {
        CompetitionLeaders leaders = new CompetitionLeaders(
                List.of(new CompetitionLeaders.PlayerLeader(7001L, "R. Lewandowski", "photo",
                        new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null), 22, null, 9)),
                List.of(),
                List.of(),
                List.of());

        assertThat(roundTrip("catalog-competition-leaders", leaders)).isEqualTo(leaders);
    }

    @Test
    void lineupsSurviveTheRoundTrip() {
        FixtureLineups lineups = new FixtureLineups(
                555L,
                OffsetDateTime.parse("2026-08-30T18:00:00Z"),
                true,
                new FixtureLineups.TeamLineup(
                        new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null),
                        "4-3-3",
                        new FixtureLineups.Kit(new FixtureLineups.KitColors("#A50044", "#FFFFFF", "#004D98"), null),
                        new FixtureLineups.Coach(3001L, "H. Flick", "photo"),
                        List.of(new FixtureLineups.LineupPlayer(7001L, "R. Lewandowski", null, 9, "F", "3:2", 26, 7, 0)),
                        List.of()),
                new FixtureLineups.TeamLineup(
                        new TeamInfo(2002L, "Levante", "LEV", "logo", null), null, null, null, List.of(), List.of()));

        assertThat(roundTrip("catalog-fixture-lineups", lineups))
                .as("kickoff timestamps have to come back as the same moment, offset included")
                .isEqualTo(lineups);
    }

    @Test
    void aDayOfFixturesSurvivesTheRoundTripAndLivesOnlyFifteenSeconds() {
        List<FixtureInfo> day = List.of(
                new FixtureInfo(555L, 39L, 2026, OffsetDateTime.parse("2026-10-17T22:30:00Z"),
                        LocalDate.parse("2026-10-18"), FixtureStatus.LIVE, 45,
                        new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null),
                        new TeamInfo(2002L, "Real Madrid", "RMA", "logo", false),
                        1, 0, "Regular Season - 9", null, null, false, 2, LivePeriod.FIRST_HALF),
                new FixtureInfo(556L, 39L, 2026, OffsetDateTime.parse("2026-10-18T14:00:00Z"),
                        LocalDate.parse("2026-10-18"), FixtureStatus.UPCOMING, null,
                        new TeamInfo(2003L, "Levante", null, null, null),
                        new TeamInfo(2004L, "Girona", "GIR", "logo", null),
                        null, null, null, null, null, false, null, null));

        assertThat(roundTrip("catalog-fixture-day", day))
                .as("a match not started keeps null goals, it does not come back as 0:0")
                .isEqualTo(day);
        assertThat(roundTrip("catalog-fixture-month", day)).isEqualTo(day);
        assertThat(((RedisCache) cacheManager.getCache("catalog-fixture-day")).getCacheConfiguration()
                .getTtlFunction().getTimeToLive(day, day))
                .as("the list carries live scores, so it may lag the database by one app refresh at most")
                .isEqualTo(Duration.ofSeconds(15));
    }

    @Test
    void theDayAndMonthListsAreCachedPerZone() {
        Cache days = cacheManager.getCache("catalog-fixture-day");
        Cache months = cacheManager.getCache("catalog-fixture-month");
        try {
            footballApi.fixtures(LocalDate.parse("2031-02-03"), null);
            footballApi.fixtures(LocalDate.parse("2031-02-03"), ZoneId.of("Europe/London"));
            footballApi.fixtures(YearMonth.parse("2031-02"), ZoneId.of("Asia/Tokyo"));

            assertThat(days.get("2031-02-03:")).as("no zone means the display zone").isNotNull();
            assertThat(days.get("2031-02-03:Europe/London")).isNotNull();
            assertThat(months.get("2031-02:Asia/Tokyo")).isNotNull();
        } finally {
            days.clear();
            months.clear();
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T roundTrip(String cacheName, T value) {
        Cache cache = cacheManager.getCache(cacheName);
        assertThat(cache).as("cache %s is configured", cacheName).isNotNull();
        SerializationPair<Object> pair = ((RedisCache) cache).getCacheConfiguration().getValueSerializationPair();
        return (T) pair.read(pair.write(value));
    }
}
