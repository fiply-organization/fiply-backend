package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface StandingRepository extends JpaRepository<Standing, Long> {

    Optional<Standing> findBySeasonAndTeam(Season season, Team team);

    boolean existsBySeason(Season season);

    @Query("select distinct s.season.id from Standing s where s.season in :seasons")
    Set<Long> findSeasonIdsWithTable(@Param("seasons") Collection<Season> seasons);

    @Query("""
            select s from Standing s
            join fetch s.team
            where s.season = :season
            order by s.groupLabel nulls first, s.rank
            """)
    List<Standing> findBySeasonOrderByRank(@Param("season") Season season);

    @Query("""
            select s from Standing s
            join fetch s.team
            where s.season.league.apiId = :leagueApiId
              and s.season.current = true
            order by s.groupLabel nulls first, s.rank
            """)
    List<Standing> findCurrentByLeagueApiId(@Param("leagueApiId") long leagueApiId);
}
