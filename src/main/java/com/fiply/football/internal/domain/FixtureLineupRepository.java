package com.fiply.football.internal.domain;

import com.fiply.football.FixtureStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FixtureLineupRepository extends JpaRepository<FixtureLineup, Long> {

    Optional<FixtureLineup> findByFixtureAndTeam(Fixture fixture, Team team);

    @Query("""
            select distinct l from FixtureLineup l
            join fetch l.team
            left join fetch l.players
            where l.fixture.apiId = :fixtureApiId
            """)
    List<FixtureLineup> findByFixtureApiId(@Param("fixtureApiId") long fixtureApiId);

    @Query("select l.fixture.apiId from FixtureLineup l where l.fixture.apiId in :fixtureApiIds")
    List<Long> findSyncedFixtureApiIds(@Param("fixtureApiIds") List<Long> fixtureApiIds);

    @Query("select distinct l.fixture.apiId from FixtureLineup l where l.fixture.apiId in :fixtureApiIds and l.outfieldShirtColor is null")
    List<Long> findFixtureApiIdsWithoutKit(@Param("fixtureApiIds") List<Long> fixtureApiIds);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerCleanSheetRow(p.playerApiId, l.team.apiId, count(f))
            from FixtureLineupPlayer p
            join p.lineup l
            join l.fixture f
            where f.season = :season
              and f.status = :finished
              and p.starter = true
              and ((l.team = f.homeTeam and f.goalsAway = 0) or (l.team = f.awayTeam and f.goalsHome = 0))
            group by p.playerApiId, l.team.apiId
            """)
    List<PlayerCleanSheetRow> countCleanSheets(@Param("season") Season season,
                                               @Param("finished") FixtureStatus finished);

    @Query("""
            select distinct l.fixture.apiId from FixtureLineup l where l.fixture.season = :season
            """)
    Set<Long> fixtureApiIdsWithLineups(@Param("season") Season season);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerLineupNumber(p.playerApiId, l.team.apiId, p.shirtNumber)
            from FixtureLineupPlayer p
            join p.lineup l
            join l.fixture f
            where p.playerApiId in :playerApiIds
              and p.shirtNumber is not null
            order by f.kickoffAt desc
            """)
    List<PlayerLineupNumber> findShirtNumbersLatestFirst(@Param("playerApiIds") Collection<Long> playerApiIds);
}
