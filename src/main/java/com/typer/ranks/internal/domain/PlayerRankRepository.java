package com.typer.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PlayerRankRepository extends JpaRepository<PlayerRank, UUID> {
}
