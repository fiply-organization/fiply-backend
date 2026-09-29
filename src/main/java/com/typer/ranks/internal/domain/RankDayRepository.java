package com.typer.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RankDayRepository extends JpaRepository<RankDay, Long> {

    List<RankDay> findByUserIdAndSportAndSeasonKeyOrderByDay(UUID userId, String sport, String seasonKey);

    @Modifying
    @Query("""
            delete from RankDay d
            where d.userId = :userId and d.sport = :sport and d.seasonKey = :seasonKey
            """)
    int deleteSeason(@Param("userId") UUID userId, @Param("sport") String sport,
                     @Param("seasonKey") String seasonKey);

    @Modifying
    @Query("delete from RankDay d where d.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);
}
