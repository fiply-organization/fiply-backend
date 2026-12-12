package com.fiply.blocks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public interface PlayerBlockRepository extends JpaRepository<PlayerBlock, UUID> {

    @Modifying
    @Query(value = """
            insert into player_blocks (id, blocker_id, blocked_id, blocked_at)
            values (:id, :blockerId, :blockedId, :blockedAt)
            on conflict (blocker_id, blocked_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("blockerId") UUID blockerId,
                       @Param("blockedId") UUID blockedId,
                       @Param("blockedAt") OffsetDateTime blockedAt);

    List<PlayerBlock> findByBlockerIdOrderByBlockedAtDescIdDesc(UUID blockerId);

    List<PlayerBlock> findByBlockedIdOrderByBlockedAtDescIdDesc(UUID blockedId);

    long countByBlockerId(UUID blockerId);

    boolean existsByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);

    @Query("""
            select count(b) > 0 from PlayerBlock b
            where (b.blockerId = :one and b.blockedId = :other)
               or (b.blockerId = :other and b.blockedId = :one)
            """)
    boolean existsEitherWay(@Param("one") UUID one, @Param("other") UUID other);

    @Modifying
    @Query("delete from PlayerBlock b where b.blockerId = :blockerId and b.blockedId = :blockedId")
    int deletePair(@Param("blockerId") UUID blockerId, @Param("blockedId") UUID blockedId);

    @Modifying
    @Query("delete from PlayerBlock b where b.blockerId = :userId or b.blockedId = :userId")
    int deleteInvolving(@Param("userId") UUID userId);
}
