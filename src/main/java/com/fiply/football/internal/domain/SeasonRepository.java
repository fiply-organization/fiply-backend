package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Long> {

    Optional<Season> findByLeagueAndYear(League league, Integer year);

    Optional<Season> findByLeague_ApiIdAndCurrentTrue(Long leagueApiId);

    Optional<Season> findByLeague_ApiIdAndYear(Long leagueApiId, Integer year);

    Optional<Season> findFirstByLeague_ApiIdAndYearLessThanOrderByYearDesc(Long leagueApiId, Integer year);

    List<Season> findByLeague_ApiIdIn(Collection<Long> leagueApiIds);

    @Query("select s from Season s join fetch s.league where s.current = true")
    List<Season> findCurrentWithLeague();
}
