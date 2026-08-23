package com.typer.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroupLeagueRepository extends JpaRepository<GroupLeague, Long> {

    List<GroupLeague> findByGroup(Group group);

    void deleteByGroup(Group group);
}
