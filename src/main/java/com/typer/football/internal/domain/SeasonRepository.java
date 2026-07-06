package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Long> {

    Optional<Season> findByLeagueAndYear(League league, Integer year);

    Optional<Season> findByLeague_ApiIdAndCurrentTrue(Long leagueApiId);
}
