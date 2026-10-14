package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface HeadToHeadPairRepository extends JpaRepository<HeadToHeadPair, Long> {

    Optional<HeadToHeadPair> findByTeamLowApiIdAndTeamHighApiId(Long teamLowApiId, Long teamHighApiId);

    default Optional<HeadToHeadPair> findByTeams(TeamPair teams) {
        return findByTeamLowApiIdAndTeamHighApiId(teams.lowApiId(), teams.highApiId());
    }
}
