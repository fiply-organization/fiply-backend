package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TeamFormSyncRepository extends JpaRepository<TeamFormSync, Long> {

    Optional<TeamFormSync> findByTeamApiId(Long teamApiId);
}
