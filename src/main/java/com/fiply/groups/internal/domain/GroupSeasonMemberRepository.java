package com.fiply.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Set;
import java.util.UUID;

public interface GroupSeasonMemberRepository extends JpaRepository<GroupSeasonMember, Long> {

    @Query("""
            select m.userId from GroupSeasonMember m
            where m.group.id = :groupId and m.leagueApiId = :leagueApiId and m.seasonYear = :seasonYear
            """)
    Set<UUID> findUserIds(@Param("groupId") UUID groupId, @Param("leagueApiId") long leagueApiId,
                          @Param("seasonYear") int seasonYear);

    @Modifying
    @Query("delete from GroupSeasonMember m where m.group = :group")
    int deleteByGroup(@Param("group") Group group);

    @Modifying
    @Query("delete from GroupSeasonMember m where m.userId = :userId")
    int deleteByUserId(@Param("userId") UUID userId);
}
