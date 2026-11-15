package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Long> {

    Optional<Season> findByLeagueAndYear(League league, Integer year);

    Optional<Season> findByLeague_ApiIdAndCurrentTrue(Long leagueApiId);

    Optional<Season> findByLeague_ApiIdAndYear(Long leagueApiId, Integer year);

    boolean existsByLeague_ApiIdAndYear(Long leagueApiId, Integer year);

    Optional<Season> findFirstByLeague_ApiIdAndYearLessThanOrderByYearDesc(Long leagueApiId, Integer year);

    @Query("select s from Season s join fetch s.league l where l.apiId in :leagueApiIds")
    List<Season> findWithLeagueByLeagueApiIds(@Param("leagueApiIds") Collection<Long> leagueApiIds);

    @Query("select s from Season s join fetch s.league l where l.apiId in :leagueApiIds and s.year in :years")
    List<Season> findWithLeagueByLeagueApiIdsAndYears(@Param("leagueApiIds") Collection<Long> leagueApiIds,
                                                      @Param("years") Collection<Integer> years);

    @Query("select s from Season s join fetch s.league where s.current = true")
    List<Season> findCurrentWithLeague();

    @Query("select s from Season s join fetch s.league where s.current = false and s.historySyncedAt is not null")
    List<Season> findPastWithHistory();
}
