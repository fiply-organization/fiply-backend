package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StandingRepository extends JpaRepository<Standing, Long> {

    Optional<Standing> findBySeasonAndTeam(Season season, Team team);

    @Query("""
            select new com.fiply.football.internal.domain.SeasonTableShape(
                       s.season.id,
                       count(distinct s.groupLabel),
                       sum(case when s.zone = com.fiply.football.QualificationZone.RELEGATION then 1L else 0L end))
            from Standing s
            where s.season in :seasons
            group by s.season.id
            """)
    List<SeasonTableShape> findTableShapes(@Param("seasons") Collection<Season> seasons);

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

    boolean existsBySeason(Season season);
}
