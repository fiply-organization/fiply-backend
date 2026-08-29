package com.typer.football.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface PlayerStatisticRepository extends JpaRepository<PlayerStatistic, Long> {

    Optional<PlayerStatistic> findBySeasonAndTeamAndPlayer(Season season, Team team, Player player);

    @Query("""
            select s from PlayerStatistic s
            join fetch s.player
            join fetch s.team
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and s.goals > 0
            order by s.goals desc, s.minutes asc
            """)
    List<PlayerStatistic> findTopScorers(@Param("leagueApiId") long leagueApiId, Limit limit);

    @Query("""
            select s from PlayerStatistic s
            join fetch s.player
            join fetch s.team
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and s.assists > 0
            order by s.assists desc, s.minutes asc
            """)
    List<PlayerStatistic> findTopAssists(@Param("leagueApiId") long leagueApiId, Limit limit);

    @Query("""
            select s from PlayerStatistic s
            join fetch s.player
            join fetch s.team
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and s.position = :position
              and s.cleanSheets > 0
            order by s.cleanSheets desc, s.appearances asc
            """)
    List<PlayerStatistic> findTopCleanSheets(@Param("leagueApiId") long leagueApiId,
                                             @Param("position") String position,
                                             Limit limit);

    List<PlayerStatistic> findBySeason(Season season);

    @Query("""
            select s.player.apiId from PlayerStatistic s
            where s.season = :season and s.goals > 0
            order by s.goals desc, s.minutes asc
            """)
    List<Long> findSeasonTopScorer(@Param("season") Season season, Limit limit);

    @Query("""
            select s.player.apiId from PlayerStatistic s
            where s.season = :season and s.assists > 0
            order by s.assists desc, s.minutes asc
            """)
    List<Long> findSeasonTopAssists(@Param("season") Season season, Limit limit);

    @Query("""
            select s.player.apiId from PlayerStatistic s
            where s.season = :season and s.position = :position and s.cleanSheets > 0
            order by s.cleanSheets desc, s.appearances asc
            """)
    List<Long> findSeasonTopCleanSheets(@Param("season") Season season,
                                        @Param("position") String position,
                                        Limit limit);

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
            select s from PlayerStatistic s
            join fetch s.player p
            join fetch s.team
            join fetch s.season
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
              and lower(p.name) like lower(concat('%', :search, '%'))
            order by (coalesce(s.goals, 0) + coalesce(s.assists, 0)) desc, p.name asc
            """)
    List<PlayerStatistic> searchPlayers(@Param("leagueApiId") long leagueApiId,
                                        @Param("search") String search,
                                        Limit limit);
}
