package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PlayerRepository extends JpaRepository<Player, Long> {

    Optional<Player> findByApiId(Long apiId);

    List<Player> findByApiIdIn(Collection<Long> apiIds);

    List<Player> findByTeamIn(Collection<Team> teams);

    boolean existsByTeam_ApiId(Long teamApiId);
}
