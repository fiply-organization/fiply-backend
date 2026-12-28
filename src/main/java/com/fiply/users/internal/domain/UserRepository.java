package com.fiply.users.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    List<User> findByIdIn(Collection<UUID> userIds);

    @Modifying
    @Query(value = """
            update users
            set last_seen_at = :now,
                last_seen_client = :client,
                signup_client = case when signup_client is null and created_at > :signUpWindowStart
                                     then :client else signup_client end
            where id = :userId
            """, nativeQuery = true)
    int markSeen(@Param("userId") UUID userId, @Param("now") OffsetDateTime now, @Param("client") String client,
                 @Param("signUpWindowStart") OffsetDateTime signUpWindowStart);

    @Query("select u from User u where u.status = com.fiply.users.internal.domain.UserStatus.SUSPENDED "
            + "and u.suspendedUntil <= :now")
    List<User> findSuspensionsEndedBy(@Param("now") java.time.OffsetDateTime now);

    @Query("select u.id from User u where u.demo = true")
    List<UUID> findDemoIds();

    @Query("""
            select u.id from User u
            where u.id in :among
              and u.status = com.fiply.users.internal.domain.UserStatus.ACTIVE
              and u.loginGenerated = false
              and u.demo = false
              and u.createdAt < :createdBefore
            """)
    List<UUID> findPlayerIdsCreatedBefore(@Param("createdBefore") java.time.OffsetDateTime createdBefore,
                                          @Param("among") java.util.Collection<UUID> among);

    @Query("""
            select u.id from User u
            where u.createdAt >= :from
              and u.createdAt < :until
              and u.status <> com.fiply.users.internal.domain.UserStatus.DELETED
              and u.demo = false
            """)
    List<UUID> findAccountIdsCreatedBetween(@Param("from") OffsetDateTime from, @Param("until") OffsetDateTime until);

    @Modifying
    @Query("""
            update User u
               set u.points = :totalPoints,
                   u.pointsCalculatedAt = :calculatedAt,
                   u.updatedAt = :calculatedAt
             where u.id = :userId
               and (u.pointsCalculatedAt is null or u.pointsCalculatedAt < :calculatedAt)
            """)
    int applyPointsIfNewer(@Param("userId") UUID userId,
                           @Param("totalPoints") int totalPoints,
                           @Param("calculatedAt") OffsetDateTime calculatedAt);

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmail(@Param("email") String email);

    @Query("select case when count(u) > 0 then true else false end from User u where lower(u.email) = lower(:email)")
    boolean existsByEmail(@Param("email") String email);

    @Query("select u from User u where lower(u.login) = lower(:login)")
    Optional<User> findByLoginIgnoreCase(@Param("login") String login);

    @Query("select case when count(u) > 0 then true else false end from User u where lower(u.login) = lower(:login)")
    boolean existsByLogin(@Param("login") String login);

    @Query("""
            select u.id from User u
             where u.loginGenerated = true
               and u.status = com.fiply.users.internal.domain.UserStatus.ACTIVE
               and u.createdAt < :before
            """)
    List<UUID> findUnfinishedSignUpsCreatedBefore(@Param("before") OffsetDateTime before);
}
