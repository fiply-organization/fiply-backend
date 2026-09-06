package com.typer.predictions.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SeasonMarketResultRepository extends JpaRepository<SeasonMarketResult, Long> {

    List<SeasonMarketResult> findByLeagueApiIdAndSeasonYear(long leagueApiId, int seasonYear);

    List<SeasonMarketResult> findByLeagueApiIdIn(java.util.Collection<Long> leagueApiIds);

    Optional<SeasonMarketResult> findByLeagueApiIdAndSeasonYearAndMarketType(
            long leagueApiId, int seasonYear, com.typer.shared.game.SeasonMarketType marketType);
}
