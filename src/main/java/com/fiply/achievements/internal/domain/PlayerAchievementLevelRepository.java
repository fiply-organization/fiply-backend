package com.fiply.achievements.internal.domain;

import com.fiply.achievements.internal.AchievementKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface PlayerAchievementLevelRepository extends JpaRepository<PlayerAchievementLevel, UUID> {

    List<PlayerAchievementLevel> findByUserIdOrderByLevel(UUID userId);

    void deleteByUserId(UUID userId);

    @Modifying
    @Query(value = "delete from user_achievements where user_id = :userId", nativeQuery = true)
    int deleteRetiredAchievements(@Param("userId") UUID userId);

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-achievements'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);

    @Modifying
    @Query(value = """
            insert into player_achievement_levels (id, user_id, achievement_key, level, earned_at)
            values (:id, :userId, :key, :level, :earnedAt)
            on conflict (user_id, achievement_key, level) do nothing
            """, nativeQuery = true)
    int earn(@Param("id") UUID id,
             @Param("userId") UUID userId,
             @Param("key") String key,
             @Param("level") int level,
             @Param("earnedAt") OffsetDateTime earnedAt);

    @Modifying
    @Query("""
            update PlayerAchievementLevel l set l.seenAt = :now
            where l.userId = :userId and l.key = :key and l.level <= :level and l.seenAt is null
            """)
    int markSeen(@Param("userId") UUID userId, @Param("key") AchievementKey key, @Param("level") int level,
                 @Param("now") OffsetDateTime now);
}
