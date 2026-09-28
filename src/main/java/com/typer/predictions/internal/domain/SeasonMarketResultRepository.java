package com.typer.predictions.internal.domain;

import com.typer.shared.game.SeasonMarketType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SeasonMarketResultRepository extends JpaRepository<SeasonMarketResult, Long> {

    List<SeasonMarketResult> findByLeagueApiIdAndSeasonYear(long leagueApiId, int seasonYear);

    List<SeasonMarketResult> findByLeagueApiIdIn(Collection<Long> leagueApiIds);

    List<SeasonMarketResult> findByLeagueApiIdAndSeasonYearAndMarketTypeOrderById(
            long leagueApiId, int seasonYear, SeasonMarketType marketType);
}
