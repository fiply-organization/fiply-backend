package com.fiply.football;

import com.fiply.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
class CatalogCacheTest {

    @Autowired
    CacheManager cacheManager;

    @Test
    void everyCatalogReadHasItsOwnCache() {
        assertThat(cacheManager.getCacheNames())
                .as("a cache the configuration forgot would be created on the fly with the default "
                        + "serializer, which cannot write our records")
                .contains("catalog-fixture-squads", "catalog-fixture-lineups", "catalog-fixture-statistics",
                        "catalog-fixture-form", "catalog-competition-leaders", "catalog-competition-standings",
                        "catalog-competition-bracket");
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
    void squadsSurviveTheRoundTrip() {
        List<PlayerCandidate> squad = List.of(
                new PlayerCandidate(7001L, "R. Lewandowski", "Attacker", 9, "photo", 2001L, 26, 7, 0, "26/27", null, null),
                new PlayerCandidate(7002L, "Unknown Reserve", null, null, null, 2001L, null, null, 0, "26/27", null, null));

        assertThat(roundTrip("catalog-fixture-squads", squad))
                .as("a player the provider reported nothing about keeps his nulls, he does not come back as zero")
                .isEqualTo(squad);
    }

    @Test
    void leaderboardsSurviveTheRoundTrip() {
        CompetitionLeaders leaders = new CompetitionLeaders(
                List.of(new CompetitionLeaders.PlayerLeader(7001L, "R. Lewandowski", "photo",
                        new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null), 22)),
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
                        new FixtureLineups.Coach(3001L, "H. Flick", "photo"),
                        List.of(new FixtureLineups.LineupPlayer(7001L, "R. Lewandowski", null, 9, "F", "3:2", 26, 7, 0)),
                        List.of()),
                new FixtureLineups.TeamLineup(
                        new TeamInfo(2002L, "Levante", "LEV", "logo", null), null, null, List.of(), List.of()));

        assertThat(roundTrip("catalog-fixture-lineups", lineups))
                .as("kickoff timestamps have to come back as the same moment, offset included")
                .isEqualTo(lineups);
    }

    @SuppressWarnings("unchecked")
    private <T> T roundTrip(String cacheName, T value) {
        Cache cache = cacheManager.getCache(cacheName);
        assertThat(cache).as("cache %s is configured", cacheName).isNotNull();
        SerializationPair<Object> pair = ((RedisCache) cache).getCacheConfiguration().getValueSerializationPair();
        return (T) pair.read(pair.write(value));
    }
}
