package com.typer.football.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface PlayerStatisticRepository extends JpaRepository<PlayerStatistic, Long> {

    Optional<PlayerStatistic> findBySeasonAndTeamAndPlayer(Season season, Team team, Player player);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.goals))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
            group by p.apiId
            having sum(s.goals) > 0
            order by sum(s.goals) desc, sum(s.minutes) asc
            """)
    List<PlayerSeasonTotal> findTopScorers(@Param("leagueApiId") long leagueApiId, Limit limit);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.assists))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
            group by p.apiId
            having sum(s.assists) > 0
            order by sum(s.assists) desc, sum(s.minutes) asc
            """)
    List<PlayerSeasonTotal> findTopAssists(@Param("leagueApiId") long leagueApiId, Limit limit);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and s.position = :position
            group by p.apiId
            having sum(s.cleanSheets) > 0
            order by sum(s.cleanSheets) desc, sum(s.appearances) asc
            """)
    List<PlayerSeasonTotal> findTopCleanSheets(@Param("leagueApiId") long leagueApiId,
                                               @Param("position") String position,
                                               Limit limit);

    List<PlayerStatistic> findBySeason(Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.goals))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.goals) > 0
            order by sum(s.goals) desc
            """)
    List<PlayerSeasonTotal> findSeasonGoalTotals(@Param("season") Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.assists))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.assists) > 0
            order by sum(s.assists) desc
            """)
    List<PlayerSeasonTotal> findSeasonAssistTotals(@Param("season") Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
            from PlayerStatistic s
            join s.player p
            where s.season = :season and s.position = :position
            group by p.apiId
            having sum(s.cleanSheets) > 0
            order by sum(s.cleanSheets) desc
            """)
    List<PlayerSeasonTotal> findSeasonCleanSheetTotals(@Param("season") Season season,
                                                       @Param("position") String position);

    @Query("select distinct s.player.apiId from PlayerStatistic s where s.season = :season")
    Set<Long> findPlayerApiIdsBySeason(@Param("season") Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerCleanSheetCount(s.player.apiId, s.cleanSheets)
            from PlayerStatistic s
            where s.season = :season
              and s.cleanSheets > 0
              and s.player.apiId in :playerApiIds
            """)
    List<PlayerCleanSheetCount> countSeasonCleanSheets(@Param("season") Season season,
                                                       @Param("playerApiIds") Collection<Long> playerApiIds);

    default List<PlayerCleanSheetCount> countSeasonCleanSheetsByPlayer(Season season, Collection<Long> playerApiIds) {
        return playerApiIds.isEmpty() ? List.of() : countSeasonCleanSheets(season, playerApiIds);
    }

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId,
                    sum(coalesce(s.goals, 0)) + sum(coalesce(s.assists, 0)))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and p.searchName like concat('%', :search, '%')
            group by p.apiId, p.name
            order by sum(coalesce(s.goals, 0)) + sum(coalesce(s.assists, 0)) desc, p.name asc
            """)
    List<PlayerSeasonTotal> searchPlayers(@Param("leagueApiId") long leagueApiId,
                                          @Param("search") String search,
                                          Limit limit);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(coalesce(s.goals, 0)))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and p.searchName like concat('%', :search, '%')
            group by p.apiId, p.name
            order by sum(coalesce(s.goals, 0)) desc, p.name asc
            """)
    List<PlayerSeasonTotal> searchByGoals(@Param("leagueApiId") long leagueApiId,
                                          @Param("search") String search,
                                          Limit limit);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(coalesce(s.assists, 0)))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and p.searchName like concat('%', :search, '%')
            group by p.apiId, p.name
            order by sum(coalesce(s.assists, 0)) desc, p.name asc
            """)
    List<PlayerSeasonTotal> searchByAssists(@Param("leagueApiId") long leagueApiId,
                                            @Param("search") String search,
                                            Limit limit);

    @Query("""
            select new com.typer.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
            from PlayerStatistic s
            join s.player p
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and s.position = :position
              and p.searchName like concat('%', :search, '%')
            group by p.apiId, p.name
            order by sum(s.cleanSheets) desc, p.name asc
            """)
    List<PlayerSeasonTotal> searchByCleanSheets(@Param("leagueApiId") long leagueApiId,
                                                @Param("position") String position,
                                                @Param("search") String search,
                                                Limit limit);

    @Query("""
            select s from PlayerStatistic s
            join fetch s.player p
            join fetch s.team
            join fetch s.season
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and p.apiId in :playerApiIds
            """)
    List<PlayerStatistic> findCurrentSeasonRows(@Param("leagueApiId") long leagueApiId,
                                                @Param("playerApiIds") Collection<Long> playerApiIds);

    boolean existsBySeason(Season season);

    @Query("""
            select new com.typer.football.internal.domain.PlayerPastTotals(p.apiId,
                    sum(s.goals), sum(s.assists), sum(s.cleanSheets))
            from PlayerStatistic s
            join s.player p
            where s.season = :season and p.apiId in :playerApiIds
            group by p.apiId
            """)
    List<PlayerPastTotals> pastTotals(@Param("season") Season season,
                                      @Param("playerApiIds") java.util.Collection<Long> playerApiIds);

    @Modifying
    @Query(value = """
            update player_statistics set clean_sheets = clean_sheets + 1
            where season_id = :seasonId
              and team_id = (select id from teams where api_id = :teamApiId)
              and player_id = (select id from players where api_id = :playerApiId)
            """, nativeQuery = true)
    int addCleanSheet(@Param("seasonId") long seasonId, @Param("teamApiId") long teamApiId,
                      @Param("playerApiId") long playerApiId);
}
