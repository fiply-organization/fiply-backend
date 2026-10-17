package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface TeamSeasonKitRepository extends JpaRepository<TeamSeasonKit, Long> {

    @Query("""
            select k from TeamSeasonKit k
            join fetch k.team
            where k.team.apiId in :teamApiIds
            order by k.seasonYear desc
            """)
    List<TeamSeasonKit> findByTeamApiIdIn(@Param("teamApiIds") Collection<Long> teamApiIds);
}
