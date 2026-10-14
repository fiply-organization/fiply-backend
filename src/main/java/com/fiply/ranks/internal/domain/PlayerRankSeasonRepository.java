package com.fiply.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlayerRankSeasonRepository extends JpaRepository<PlayerRankSeason, Long> {

    interface LadderRow {
        String getUserId();

        String getTier();

        Double getBar();

        Integer getSettledCount();

        Double getAccuracy();

        Long getPosition();

        Long getPlaceInTier();
    }

    interface LadderSize {
        Long getRanked();

        Long getUnranked();
    }

    interface PreviousPosition {
        String getUserId();

        Long getPosition();
    }

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-rank'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);

    Optional<PlayerRankSeason> findByUserIdAndSportAndSeasonKey(UUID userId, String sport, String seasonKey);

    List<PlayerRankSeason> findByUserIdAndSport(UUID userId, String sport);

    @Modifying
    @Query("delete from PlayerRankSeason s where s.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);

    @Query(value = """
            select cast(l.user_id as varchar) as "userId", l.tier as tier, l.bar as bar, l.settled_count as "settledCount",
                   l.accuracy as accuracy, l.position as position, l.place_in_tier as "placeInTier"
            from (
                select s.user_id, s.tier, s.bar, s.settled_count, s.accuracy,
                       row_number() over (order by s.tier_index desc,
                               case when s.tier_index >= 0 then floor(s.bar) else s.settled_count end desc,
                               s.accuracy desc nulls last, s.user_id) as position,
                       row_number() over (partition by s.tier_index order by
                               case when s.tier_index >= 0 then floor(s.bar) else s.settled_count end desc,
                               s.accuracy desc nulls last, s.user_id) as place_in_tier
                from player_rank_seasons s
                where s.sport = :sport and s.season_key = :seasonKey
                  and (:everyone = true or s.user_id in (:players))
                  and s.tier_index between :minTier and :maxTier
            ) l
            where l.position between :fromPosition and :toPosition
            order by l.position
            """, nativeQuery = true)
    List<LadderRow> ladder(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                          @Param("everyone") boolean everyone, @Param("players") Collection<UUID> players,
                          @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                          @Param("fromPosition") long fromPosition, @Param("toPosition") long toPosition);

    @Query(value = """
            select l.position
            from (
                select s.user_id,
                       row_number() over (order by s.tier_index desc,
                               case when s.tier_index >= 0 then floor(s.bar) else s.settled_count end desc,
                               s.accuracy desc nulls last, s.user_id) as position
                from player_rank_seasons s
                where s.sport = :sport and s.season_key = :seasonKey
                  and (:everyone = true or s.user_id in (:players))
                  and s.tier_index between :minTier and :maxTier
            ) l
            where l.user_id = :userId
            """, nativeQuery = true)
    Optional<Long> positionOf(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                              @Param("everyone") boolean everyone, @Param("players") Collection<UUID> players,
                              @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                              @Param("userId") UUID userId);

    @Query(value = """
            select count(*) as ranked, count(*) filter (where s.tier_index < 0) as unranked
            from player_rank_seasons s
            where s.sport = :sport and s.season_key = :seasonKey
              and (:everyone = true or s.user_id in (:players))
                  and s.tier_index between :minTier and :maxTier
            """, nativeQuery = true)
    LadderSize ladderSize(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                              @Param("everyone") boolean everyone, @Param("players") Collection<UUID> players,
                              @Param("minTier") int minTier, @Param("maxTier") int maxTier);

    @Query(value = """
            select cast(p.user_id as varchar) as "userId", p.position as position
            from (
                select d.user_id,
                       row_number() over (order by d.tier_index desc,
                               case when d.tier_index >= 0 then floor(d.bar) else d.settled_count end desc,
                               d.accuracy desc nulls last, d.user_id) as position
                from (
                    select latest.* from (
                        select distinct on (r.user_id) r.user_id, r.tier_index, r.bar, r.settled_count, r.accuracy
                        from rank_days r
                        where r.sport = :sport and r.season_key = :seasonKey and r.day < :today
                          and (:everyone = true or r.user_id in (:players))
                        order by r.user_id, r.day desc
                    ) latest
                    where latest.tier_index between :minTier and :maxTier
                ) d
            ) p
            where p.user_id in (:pageUsers)
            """, nativeQuery = true)
    List<PreviousPosition> previousPositions(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                     @Param("today") LocalDate today, @Param("everyone") boolean everyone,
                                     @Param("players") Collection<UUID> players,
                                     @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                     @Param("pageUsers") Collection<UUID> pageUsers);
}
