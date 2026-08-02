package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByApiId(Long apiId);

    List<Team> findByApiIdIn(Collection<Long> apiIds);

    @Query("""
            select distinct t from Team t
            where lower(t.name) like lower(concat('%', :search, '%'))
              and (t in (select f.homeTeam from Fixture f
                         where f.season.league.apiId = :leagueApiId and f.season.current = true)
                or t in (select f.awayTeam from Fixture f
                         where f.season.league.apiId = :leagueApiId and f.season.current = true))
            order by t.name
            """)
    List<Team> searchByCompetition(@Param("leagueApiId") long leagueApiId, @Param("search") String search);
}
