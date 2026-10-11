package com.fiply.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GroupLeagueRepository extends JpaRepository<GroupLeague, Long> {

    List<GroupLeague> findByGroup(Group group);

    List<GroupLeague> findByGroupAndFinishedAtIsNull(Group group);

    List<GroupLeague> findByFinishedAtIsNull();

    Optional<GroupLeague> findByGroupAndLeagueApiIdAndSeasonYear(Group group, long leagueApiId, int seasonYear);

    void deleteByGroup(Group group);
}
