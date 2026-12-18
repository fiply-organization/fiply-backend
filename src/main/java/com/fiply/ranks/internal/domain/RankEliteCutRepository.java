package com.fiply.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RankEliteCutRepository extends JpaRepository<RankEliteCut, Long> {

    List<RankEliteCut> findByUserIdAndSportAndSeasonKeyOrderByDecidedAtAscIdAsc(UUID userId, String sport,
                                                                               String seasonKey);

    @Modifying
    @Query("""
            delete from RankEliteCut c
            where c.userId = :userId and c.sport = :sport and c.seasonKey = :seasonKey
            """)
    int deleteSeason(@Param("userId") UUID userId, @Param("sport") String sport,
                     @Param("seasonKey") String seasonKey);

    @Modifying
    @Query("delete from RankEliteCut c where c.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);
}
