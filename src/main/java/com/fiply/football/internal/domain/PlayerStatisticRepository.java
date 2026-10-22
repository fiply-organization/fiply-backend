package com.fiply.football.internal.domain;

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
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.goals))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.goals) > 0
            order by sum(s.goals) desc, sum(s.minutes) asc
            """)
    List<PlayerSeasonTotal> findTopScorers(@Param("season") Season season, Limit limit);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.assists))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.assists) > 0
            order by sum(s.assists) desc, sum(s.minutes) asc
            """)
    List<PlayerSeasonTotal> findTopAssists(@Param("season") Season season, Limit limit);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
              and s.position = :position
            group by p.apiId
            having sum(s.cleanSheets) > 0
            order by sum(s.cleanSheets) desc, sum(s.appearances) asc
            """)
    List<PlayerSeasonTotal> findTopCleanSheets(@Param("season") Season season,
                                               @Param("position") String position,
                                               Limit limit);

    List<PlayerStatistic> findBySeason(Season season);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.goals))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.goals) > 0
            order by sum(s.goals) desc
            """)
    List<PlayerSeasonTotal> findSeasonGoalTotals(@Param("season") Season season);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.assists))
            from PlayerStatistic s
            join s.player p
            where s.season = :season
            group by p.apiId
            having sum(s.assists) > 0
            order by sum(s.assists) desc
            """)
    List<PlayerSeasonTotal> findSeasonAssistTotals(@Param("season") Season season);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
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
            select new com.fiply.football.internal.domain.PlayerCleanSheetCount(s.player.apiId, s.cleanSheets)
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
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId,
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
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(coalesce(s.goals, 0)))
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
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(coalesce(s.assists, 0)))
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
            select new com.fiply.football.internal.domain.PlayerSeasonTotal(p.apiId, sum(s.cleanSheets))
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

    @Query("""
            select s from PlayerStatistic s
            join fetch s.player p
            join fetch s.team
            join fetch s.season
            where s.season = :season
              and p.apiId in :playerApiIds
            """)
    List<PlayerStatistic> findSeasonRows(@Param("season") Season season,
                                         @Param("playerApiIds") Collection<Long> playerApiIds);

    boolean existsBySeason(Season season);

    @Query("""
            select new com.fiply.football.internal.domain.PlayerPastTotals(p.apiId,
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

    @Query(value = """
            select p.api_id
            from player_statistics s
            join players p on p.id = s.player_id
            join seasons se on se.id = s.season_id
            join leagues l on l.id = se.league_id
            left join (
                select ps.player_id,
                       sum(ps.goals) as goals,
                       sum(ps.assists) as assists,
                       sum(ps.clean_sheets) as clean_sheets
                from player_statistics ps
                where ps.season_id = :previousSeasonId
                group by ps.player_id
            ) prev on prev.player_id = p.id
            where l.api_id = :leagueApiId
              and se.current = true
              and p.search_name like concat('%', :search, '%')
              and (cast(:position as varchar) is null or s.position = cast(:position as varchar))
            group by p.api_id, p.name, prev.goals, prev.assists, prev.clean_sheets
            order by case cast(:metric as varchar)
                         when 'GOALS' then prev.goals
                         when 'ASSISTS' then prev.assists
                         when 'CLEAN_SHEETS' then prev.clean_sheets
                         when 'GOALS_AND_ASSISTS' then
                             case when prev.goals is null and prev.assists is null then null
                                  else coalesce(prev.goals, 0) + coalesce(prev.assists, 0) end
                     end desc nulls last,
                     case cast(:metric as varchar)
                         when 'GOALS' then sum(coalesce(s.goals, 0))
                         when 'ASSISTS' then sum(coalesce(s.assists, 0))
                         when 'CLEAN_SHEETS' then sum(s.clean_sheets)
                         when 'CLEAN_SHEETS_UNKNOWN' then sum(s.clean_sheets)
                         else sum(coalesce(s.goals, 0)) + sum(coalesce(s.assists, 0))
                     end desc,
                     p.name asc
            limit :size
            """, nativeQuery = true)
    List<Long> rankByPreviousSeason(@Param("leagueApiId") long leagueApiId,
                                    @Param("previousSeasonId") long previousSeasonId,
                                    @Param("search") String search,
                                    @Param("position") String position,
                                    @Param("metric") String metric,
                                    @Param("size") int size);
}
