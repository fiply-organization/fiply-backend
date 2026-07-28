package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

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
}
