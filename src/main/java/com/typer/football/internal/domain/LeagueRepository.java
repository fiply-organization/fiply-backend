package com.typer.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LeagueRepository extends JpaRepository<League, Long> {

    Optional<League> findByApiId(Long apiId);

    List<League> findAllByOrderByCountryNameAscNameAsc();
}
