package com.typer.football.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CleanSheetBacklogRepository extends JpaRepository<CleanSheetBacklogEntry, Long> {

    List<CleanSheetBacklogEntry> findByCountedAtIsNullOrderById(Limit limit);

    boolean existsBySeasonAndCountedAtIsNull(Season season);

    boolean existsBySeason(Season season);
}
