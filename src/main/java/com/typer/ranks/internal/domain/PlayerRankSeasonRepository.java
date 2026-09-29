package com.typer.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlayerRankSeasonRepository extends JpaRepository<PlayerRankSeason, Long> {

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-rank'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);

    Optional<PlayerRankSeason> findByUserIdAndSportAndSeasonKey(UUID userId, String sport, String seasonKey);

    List<PlayerRankSeason> findByUserIdAndSport(UUID userId, String sport);

    @Modifying
    @Query("delete from PlayerRankSeason s where s.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);
}
