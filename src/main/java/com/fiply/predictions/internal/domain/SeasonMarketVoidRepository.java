package com.fiply.predictions.internal.domain;

import com.fiply.shared.game.SeasonMarketType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SeasonMarketVoidRepository extends JpaRepository<SeasonMarketVoid, Long> {

    List<SeasonMarketVoid> findByLeagueApiIdAndSeasonYear(long leagueApiId, int seasonYear);

    List<SeasonMarketVoid> findByLeagueApiIdIn(Collection<Long> leagueApiIds);

    @Modifying
    @Query("""
            delete from SeasonMarketVoid marker
            where marker.leagueApiId = :leagueApiId
              and marker.seasonYear = :seasonYear
              and marker.marketType in :types
            """)
    int deleteSettled(@Param("leagueApiId") long leagueApiId, @Param("seasonYear") int seasonYear,
                      @Param("types") Collection<SeasonMarketType> types);
}
