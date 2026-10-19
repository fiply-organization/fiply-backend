package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByApiId(Long apiId);

    List<Player> findByApiIdIn(Collection<Long> apiIds);

    @Query("""
            select p from Player p
            left join fetch p.team
            where p.apiId in :apiIds
            """)
    List<Player> findWithTeamByApiIdIn(@Param("apiIds") Collection<Long> apiIds);
}
