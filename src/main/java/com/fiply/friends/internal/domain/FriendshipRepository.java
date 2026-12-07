package com.fiply.friends.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FriendshipRepository extends JpaRepository<Friendship, UUID> {

    @Query("""
            select f from Friendship f
            where (f.inviterId = :one and f.inviteeId = :other)
               or (f.inviterId = :other and f.inviteeId = :one)
            """)
    Optional<Friendship> findBetween(@Param("one") UUID one, @Param("other") UUID other);

    @Query("""
            select f from Friendship f
            where (f.inviterId = :userId or f.inviteeId = :userId) and f.acceptedAt is not null
            order by f.acceptedAt desc, f.id
            """)
    List<Friendship> findFriendshipsOf(@Param("userId") UUID userId);

    @Query("""
            select f from Friendship f
            where f.inviteeId = :userId and f.acceptedAt is null
            order by f.createdAt desc, f.id
            """)
    List<Friendship> findInvitationsTo(@Param("userId") UUID userId);

    @Query("""
            select f from Friendship f
            where f.inviterId = :userId and f.acceptedAt is null
            order by f.createdAt desc, f.id
            """)
    List<Friendship> findInvitationsFrom(@Param("userId") UUID userId);

    @Modifying
    @Query("""
            delete from Friendship f
            where ((f.inviterId = :one and f.inviteeId = :other)
                or (f.inviterId = :other and f.inviteeId = :one))
              and f.acceptedAt is null
            """)
    int deleteInvitationBetween(@Param("one") UUID one, @Param("other") UUID other);

    @Modifying
    @Query("""
            delete from Friendship f
            where (f.inviterId = :one and f.inviteeId = :other)
               or (f.inviterId = :other and f.inviteeId = :one)
            """)
    int deleteBetween(@Param("one") UUID one, @Param("other") UUID other);

    @Modifying
    @Query("delete from Friendship f where f.inviterId = :userId or f.inviteeId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);
}
