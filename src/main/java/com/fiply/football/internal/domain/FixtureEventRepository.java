package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface FixtureEventRepository extends JpaRepository<FixtureEvent, Long> {

    List<FixtureEvent> findByFixture(Fixture fixture);

    @Query("""
            select e from FixtureEvent e
            where e.fixture.apiId in :fixtureApiIds
              and (e.playerApiId in :playerApiIds or e.assistPlayerApiId in :playerApiIds)
            """)
    List<FixtureEvent> findByFixtureApiIdsAndPlayers(@Param("fixtureApiIds") Collection<Long> fixtureApiIds,
                                                     @Param("playerApiIds") Collection<Long> playerApiIds);

    @Modifying
    @Query("delete from FixtureEvent e where e.fixture = :fixture")
    void deleteByFixture(@Param("fixture") Fixture fixture);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerEventCount(e.playerApiId, count(e))
            from FixtureEvent e
            where e.fixture.season = :season
              and e.type = :goalType
              and (e.detail is null or e.detail not in :nonScoring)
              and (e.comments is null or e.comments not like concat('%', :shootout, '%'))
              and e.playerApiId in :playerApiIds
            group by e.playerApiId
            """)
    List<PlayerEventCount> countSeasonGoals(@Param("season") Season season,
                                            @Param("playerApiIds") Collection<Long> playerApiIds,
                                            @Param("goalType") String goalType,
                                            @Param("nonScoring") Collection<String> nonScoring,
                                            @Param("shootout") String shootout);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerEventCount(e.assistPlayerApiId, count(e))
            from FixtureEvent e
            where e.fixture.season = :season
              and e.type = :goalType
              and (e.detail is null or e.detail not in :nonScoring)
              and (e.comments is null or e.comments not like concat('%', :shootout, '%'))
              and e.assistPlayerApiId in :playerApiIds
            group by e.assistPlayerApiId
            """)
    List<PlayerEventCount> countSeasonAssists(@Param("season") Season season,
                                              @Param("playerApiIds") Collection<Long> playerApiIds,
                                              @Param("goalType") String goalType,
                                              @Param("nonScoring") Collection<String> nonScoring,
                                              @Param("shootout") String shootout);

    default List<PlayerEventCount> countSeasonGoalsByPlayer(Season season, Collection<Long> playerApiIds) {
        return playerApiIds.isEmpty()
                ? List.of()
                : countSeasonGoals(season, playerApiIds, FixtureEvent.TYPE_GOAL,
                FixtureEvent.NON_SCORING_GOAL_DETAILS, FixtureEvent.SHOOTOUT_COMMENT);
    }

    default List<PlayerEventCount> countSeasonAssistsByPlayer(Season season, Collection<Long> playerApiIds) {
        return playerApiIds.isEmpty()
                ? List.of()
                : countSeasonAssists(season, playerApiIds, FixtureEvent.TYPE_GOAL,
                FixtureEvent.NON_SCORING_GOAL_DETAILS, FixtureEvent.SHOOTOUT_COMMENT);
    }
}
