package com.typer.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface PlayerRankRepository extends JpaRepository<PlayerRank, UUID> {

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-rank'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);
}
