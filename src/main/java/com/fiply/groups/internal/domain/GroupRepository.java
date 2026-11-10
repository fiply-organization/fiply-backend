package com.fiply.groups.internal.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface GroupRepository extends JpaRepository<Group, UUID> {

    Optional<Group> findByInviteCode(String inviteCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Group g where g.inviteCode = :inviteCode")
    Optional<Group> lockByInviteCode(@Param("inviteCode") String inviteCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Group g where g.id = :id")
    Optional<Group> lockById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select g from Group g
            where g.id in (select m.group.id from GroupMember m where m.userId = :userId)
            order by g.id
            """)
    List<Group> lockGroupsOfMember(@Param("userId") UUID userId);

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('group-create'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockCreator(@Param("userId") UUID userId);

    long countByCreatedBy(UUID createdBy);

    @Modifying
    @Query("update Group g set g.createdBy = null where g.createdBy = :userId")
    void forgetCreator(@Param("userId") UUID userId);

    @Query("""
            select new com.fiply.groups.internal.domain.GroupLeagueRow(
                gl.group.id, gl.leagueApiId, gl.seasonYear, gl.countedFrom, gl.finishedAt)
            from GroupLeague gl
            where gl.group.id in :groupIds
            order by gl.leagueApiId, gl.seasonYear desc
            """)
    List<GroupLeagueRow> findLeaguesByGroupIds(@Param("groupIds") Collection<UUID> groupIds);

    @Query("select gm.group from GroupMember gm where gm.userId = :userId order by gm.group.name")
    List<Group> findGroupsByMember(@Param("userId") UUID userId);

    @Query("""
            select gm.group.id from GroupMember gm
            where gm.userId = :userId and gm.role = com.fiply.groups.internal.domain.MemberRole.OWNER
            """)
    Set<UUID> findGroupIdsOwnedBy(@Param("userId") UUID userId);

    @Query("select gm.userId from GroupMember gm where gm.group.id = :groupId")
    Set<UUID> findMemberUserIds(@Param("groupId") UUID groupId);

    @Query("""
            select new com.fiply.groups.internal.domain.GroupMemberRow(gm.group.id, gm.userId)
            from GroupMember gm
            where gm.group.id in :groupIds
            order by gm.joinedAt, gm.userId
            """)
    List<GroupMemberRow> findMembersByGroupIds(@Param("groupIds") Collection<UUID> groupIds);

    @Query("""
            select count(gm) > 0 from GroupMember gm
            where gm.group.id = :groupId and gm.userId = :userId
            """)
    boolean isMember(@Param("groupId") UUID groupId, @Param("userId") UUID userId);

    @Query("""
            select distinct peer.userId from GroupMember peer
            where peer.group in (select gm.group from GroupMember gm where gm.userId = :userId)
            """)
    Set<UUID> findPeerUserIds(@Param("userId") UUID userId);

    @Query("""
            select distinct g from Group g
            join GroupMember gm on gm.group = g
            join GroupLeague gl on gl.group = g
            where gm.userId = :userId
              and gl.leagueApiId = :leagueApiId
              and gl.finishedAt is null
            order by g.name
            """)
    List<Group> findGroupsByMemberAndLeague(@Param("userId") UUID userId, @Param("leagueApiId") long leagueApiId);

    @Query("""
            select distinct gl.leagueApiId from GroupLeague gl
            join GroupMember gm on gm.group = gl.group
            where gm.userId = :userId
              and gl.finishedAt is null
            """)
    Set<Long> findActiveLeaguesOfMember(@Param("userId") UUID userId);
}
