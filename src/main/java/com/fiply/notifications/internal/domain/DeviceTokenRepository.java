package com.fiply.notifications.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    Optional<DeviceToken> findByToken(String token);

    @Modifying(clearAutomatically = true)
    @Query(value = """
            insert into device_tokens (user_id, token, platform, push_texts, created_at, last_seen_at)
            values (:userId, :token, :platform, :pushTexts, :now, :now)
            on conflict (token) do update set
                user_id = excluded.user_id,
                platform = excluded.platform,
                push_texts = excluded.push_texts,
                last_seen_at = excluded.last_seen_at
            """, nativeQuery = true)
    void upsert(@Param("userId") UUID userId, @Param("token") String token, @Param("platform") String platform,
                @Param("pushTexts") int pushTexts, @Param("now") OffsetDateTime now);

    List<DeviceToken> findByUserIdIn(Collection<UUID> userIds);

    @Query("select distinct device.userId from DeviceToken device where device.pushTexts >= :pushTexts")
    List<UUID> findUserIdsWithPushTextsAtLeast(@Param("pushTexts") int pushTexts);

    @Modifying
    @Query("delete from DeviceToken device where device.token in :tokens")
    int deleteByTokenIn(@Param("tokens") Collection<String> tokens);

    void deleteByUserId(UUID userId);
}
