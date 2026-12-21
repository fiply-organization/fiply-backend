package com.fiply.groups.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MemberInvitationRepository extends JpaRepository<MemberInvitation, Long> {

    Optional<MemberInvitation> findByGroupAndInviteeId(Group group, UUID inviteeId);

    @Query("""
            select i from MemberInvitation i join fetch i.group
            where i.inviteeId = :inviteeId
            order by i.createdAt desc, i.id desc
            """)
    List<MemberInvitation> findWaitingFor(@Param("inviteeId") UUID inviteeId);

    @Query("select i from MemberInvitation i join fetch i.group where i.inviterId = :inviterId order by i.createdAt desc")
    List<MemberInvitation> findSentBy(@Param("inviterId") UUID inviterId);

    @Query("""
            select i.group.id from MemberInvitation i
            where i.inviteeId = :inviteeId and i.group.id in :groupIds
            """)
    Set<UUID> findInvitedGroupIds(@Param("inviteeId") UUID inviteeId, @Param("groupIds") Collection<UUID> groupIds);

    @Modifying
    @Query("""
            delete from MemberInvitation i
            where i.group.id = :groupId and i.inviteeId = :inviteeId and i.inviterId = :inviterId
            """)
    int deleteSent(@Param("groupId") UUID groupId, @Param("inviteeId") UUID inviteeId,
                   @Param("inviterId") UUID inviterId);

    @Modifying
    @Query("delete from MemberInvitation i where i.group.id = :groupId and i.inviterId = :inviterId")
    int deleteSentFrom(@Param("groupId") UUID groupId, @Param("inviterId") UUID inviterId);

    @Modifying
    @Query("delete from MemberInvitation i where i.group.id = :groupId and i.inviteeId = :inviteeId")
    int deleteReceived(@Param("groupId") UUID groupId, @Param("inviteeId") UUID inviteeId);

    @Modifying
    @Query("""
            delete from MemberInvitation i
            where (i.inviterId = :one and i.inviteeId = :other)
               or (i.inviterId = :other and i.inviteeId = :one)
            """)
    int deleteBetween(@Param("one") UUID one, @Param("other") UUID other);

    @Modifying
    @Query("delete from MemberInvitation i where i.inviteeId = :userId or i.inviterId = :userId")
    void deleteAllOf(@Param("userId") UUID userId);
}
