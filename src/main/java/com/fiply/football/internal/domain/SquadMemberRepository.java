package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SquadMemberRepository extends JpaRepository<SquadMember, Long> {

    @Query("""
            select m from SquadMember m
            join fetch m.player
            join fetch m.team
            where m.team in :teams
            """)
    List<SquadMember> findWithPlayersByTeamIn(@Param("teams") Collection<Team> teams);

    @Query("""
            select m from SquadMember m
            join fetch m.player
            join fetch m.team
            where m.player.apiId in :playerApiIds
            """)
    List<SquadMember> findWithTeamsByPlayerApiIdIn(@Param("playerApiIds") Collection<Long> playerApiIds);

    @Query("""
            select m from SquadMember m
            join fetch m.player
            where m.team = :team
            """)
    List<SquadMember> findWithPlayersByTeam(@Param("team") Team team);

    boolean existsByTeam_ApiId(Long teamApiId);

    @Modifying
    @Query("""
            delete from SquadMember m
            where m.team = :team
              and m.player not in (select p from Player p where p.apiId in :playerApiIds)
            """)
    int deleteByTeamExcept(@Param("team") Team team, @Param("playerApiIds") Collection<Long> playerApiIds);
}
