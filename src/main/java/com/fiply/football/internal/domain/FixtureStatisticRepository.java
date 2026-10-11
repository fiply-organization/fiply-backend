package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FixtureStatisticRepository extends JpaRepository<FixtureStatistic, Long> {

    Optional<FixtureStatistic> findByFixtureAndTeam(Fixture fixture, Team team);

    @Query("""
            select s from FixtureStatistic s
            join fetch s.team
            where s.fixture.apiId = :fixtureApiId
            """)
    List<FixtureStatistic> findByFixtureApiId(@Param("fixtureApiId") long fixtureApiId);
}
