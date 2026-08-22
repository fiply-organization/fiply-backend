package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface FixtureEventRepository extends JpaRepository<FixtureEvent, Long> {

    List<FixtureEvent> findByFixture(Fixture fixture);

    @Modifying
    @Query("delete from FixtureEvent e where e.fixture = :fixture")
    void deleteByFixture(@Param("fixture") Fixture fixture);

    @Query("""
            select new com.typer.football.internal.domain.PlayerEventCount(e.playerApiId, count(e))
            from FixtureEvent e
            where e.fixture.season = :season
              and e.type = 'Goal'
              and (e.detail is null or e.detail not in ('Own Goal', 'Missed Penalty'))
              and e.playerApiId is not null
            group by e.playerApiId
            """)
    List<PlayerEventCount> countSeasonGoalsByPlayer(@Param("season") Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerEventCount(e.assistPlayerApiId, count(e))
            from FixtureEvent e
            where e.fixture.season = :season
              and e.type = 'Goal'
              and (e.detail is null or e.detail not in ('Own Goal', 'Missed Penalty'))
              and e.assistPlayerApiId is not null
            group by e.assistPlayerApiId
            """)
    List<PlayerEventCount> countSeasonAssistsByPlayer(@Param("season") Season season);
}
