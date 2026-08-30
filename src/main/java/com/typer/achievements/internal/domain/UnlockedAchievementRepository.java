package com.typer.achievements.internal.domain;

import com.typer.achievements.internal.UnlockedBadge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface UnlockedAchievementRepository extends JpaRepository<UnlockedAchievement, UUID> {

    @Query("""
            select new com.typer.achievements.internal.UnlockedBadge(a.code, a.unlockedAt)
            from UnlockedAchievement a
            where a.userId = :userId
            """)
    List<UnlockedBadge> findBadgesOf(@Param("userId") UUID userId);

    void deleteByUserId(UUID userId);

    @Modifying
    @Query(value = """
            insert into user_achievements (id, user_id, code, unlocked_at)
            values (:id, :userId, :code, :unlockedAt)
            on conflict (user_id, code) do nothing
            """, nativeQuery = true)
    int unlock(@Param("id") UUID id,
               @Param("userId") UUID userId,
               @Param("code") String code,
               @Param("unlockedAt") OffsetDateTime unlockedAt);
}
