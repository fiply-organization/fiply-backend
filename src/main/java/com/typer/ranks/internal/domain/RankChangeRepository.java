package com.typer.ranks.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RankChangeRepository extends JpaRepository<RankChange, Long> {

    List<RankChange> findByUserIdOrderByChangedAtDescIdDesc(UUID userId, Limit limit);

    void deleteByUserId(UUID userId);
}
