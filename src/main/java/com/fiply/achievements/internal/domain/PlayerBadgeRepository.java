package com.fiply.achievements.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PlayerBadgeRepository extends JpaRepository<PlayerBadge, UUID> {

    List<PlayerBadge> findByUserIdOrderByBadgeKeyDesc(UUID userId);

    void deleteByUserId(UUID userId);

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-badges'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);

    @Modifying
    @Query(value = """
            insert into player_badges (id, user_id, sport, badge_key, challenge_type, target, earned_at)
            values (:id, :userId, :sport, :badgeKey, :challengeType, :target, :earnedAt)
            on conflict (user_id, sport, badge_key) do nothing
            """, nativeQuery = true)
    int earn(@Param("id") UUID id,
             @Param("userId") UUID userId,
             @Param("sport") String sport,
             @Param("badgeKey") String badgeKey,
             @Param("challengeType") String challengeType,
             @Param("target") int target,
             @Param("earnedAt") OffsetDateTime earnedAt);

    @Modifying
    @Query("""
            update PlayerBadge b set b.seenAt = :now
            where b.userId = :userId and b.badgeKey in :badgeKeys and b.seenAt is null
            """)
    int markSeen(@Param("userId") UUID userId, @Param("badgeKeys") Collection<String> badgeKeys,
                 @Param("now") OffsetDateTime now);
}
