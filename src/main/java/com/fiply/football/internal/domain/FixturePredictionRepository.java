package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface FixturePredictionRepository extends JpaRepository<FixturePrediction, Long> {

    Optional<FixturePrediction> findByFixture(Fixture fixture);

    @Query("select p from FixturePrediction p where p.fixture.apiId = :fixtureApiId")
    Optional<FixturePrediction> findByFixtureApiId(@Param("fixtureApiId") long fixtureApiId);

    @Query("""
            select p.fixture.apiId from FixturePrediction p
            where p.fixture.apiId in :fixtureApiIds and p.fetchedAt > :freshSince
            """)
    List<Long> findFreshFixtureApiIds(@Param("fixtureApiIds") List<Long> fixtureApiIds,
                                      @Param("freshSince") OffsetDateTime freshSince);
}
