package com.fiply.ranks.internal.domain;

import com.fiply.ranks.internal.RankEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface RankEventRepository extends JpaRepository<RankEvent, Long> {

    List<RankEvent> findByUserIdAndSportAndSeasonKeyAndKindInOrderByOccurredAtAscIdAsc(
            UUID userId, String sport, String seasonKey, Collection<RankEventType> kinds);

    List<RankEvent> findByUserIdAndSportAndSeenAtIsNullOrderByOccurredAtAscIdAsc(UUID userId, String sport);

    List<RankEvent> findByUserIdOrderByOccurredAtAscIdAsc(UUID userId);

    List<RankEvent> findBySportAndSeasonKeyAndKind(String sport, String seasonKey, RankEventType kind);

    @Modifying
    @Query("""
            update RankEvent e set e.seenAt = :now
            where e.userId = :userId and e.id <= :upTo and e.seenAt is null
            """)
    int markSeen(@Param("userId") UUID userId, @Param("upTo") long upTo, @Param("now") OffsetDateTime now);

    @Modifying
    @Query(value = """
            insert into rank_events (user_id, sport, season_key, kind, tier, occurred_at)
            select s.user_id, s.sport, s.season_key, :kind, s.tier, :now
            from player_rank_seasons s
            where s.sport = :sport and s.season_key = :seasonKey
            """, nativeQuery = true)
    int recordSeasonEnd(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                        @Param("kind") String kind, @Param("now") OffsetDateTime now);

    @Modifying
    @Query(value = """
            insert into rank_announcements (sport, season_key, kind, announced_at)
            values (:sport, :seasonKey, :kind, :now)
            on conflict do nothing
            """, nativeQuery = true)
    int claimAnnouncement(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                          @Param("kind") String kind, @Param("now") OffsetDateTime now);

    @Modifying
    @Query("""
            delete from RankEvent e
            where e.userId = :userId and e.sport = :sport and e.seasonKey = :seasonKey
            """)
    int deleteSeason(@Param("userId") UUID userId, @Param("sport") String sport,
                     @Param("seasonKey") String seasonKey);

    @Modifying
    @Query("delete from RankEvent e where e.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);
}
