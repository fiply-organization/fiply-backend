package com.typer.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface GroupRepository extends JpaRepository<Group, UUID> {

    @Query("select gm.group from GroupMember gm where gm.userId = :userId order by gm.group.name")
    List<Group> findGroupsByMember(@Param("userId") UUID userId);

    @Query("""
            select distinct gm.group from GroupMember gm, GroupLeague gl
            where gm.group = gl.group
              and gm.userId = :userId
              and gl.leagueApiId = :leagueApiId
            order by gm.group.name
            """)
    List<Group> findGroupsByMemberAndLeague(@Param("userId") UUID userId, @Param("leagueApiId") long leagueApiId);
}
