package com.fiply.ranks.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlayerRankSeasonRepository extends JpaRepository<PlayerRankSeason, Long> {

    String STANDING_KEY_OF_S = """
            -s.tier_index, -(case when s.tier_index >= 0 then floor(s.bar) else s.settled_count end),
            -coalesce(floor(s.elite_points), -1), -coalesce(s.accuracy, cast('-Infinity' as double precision)), s.user_id""";

    String STANDING_KEY_OF_V = """
            -v.tier_index, -(case when v.tier_index >= 0 then floor(v.bar) else v.settled_count end),
            -coalesce(floor(v.elite_points), -1), -coalesce(v.accuracy, cast('-Infinity' as double precision)), v.user_id""";

    String SEASON = " where s.sport = :sport and s.season_key = :seasonKey"
            + " and -s.tier_index between -:maxTier and -:minTier ";

    String IN_CIRCLE = " and s.user_id in (:players) ";

    String NOT_HIDDEN = " and s.user_id not in (:hidden) ";

    String LADDER_SELECT = """
            select cast(s.user_id as varchar) as "userId", s.tier as tier, s.tier_index as "tierIndex", s.bar as bar,
                   s.elite_points as "elitePoints", s.settled_count as "settledCount", s.accuracy as accuracy
            from player_rank_seasons s""";

    String LADDER_PAGE = " order by " + STANDING_KEY_OF_S + " offset :skip limit :take";

    String POSITION_SELECT = """
            select 1 + (
                select count(*) from player_rank_seasons s""";

    String POSITION_AHEAD = " and (" + STANDING_KEY_OF_S + ") < (" + STANDING_KEY_OF_V + """
            )
            )
            from player_rank_seasons v
            where v.user_id = :userId and v.sport = :sport and v.season_key = :seasonKey
              and v.tier_index between :minTier and :maxTier""";

    String TIERS_SELECT = """
            select s.tier_index as "tierIndex", count(*) as players
            from player_rank_seasons s""";

    String TIERS_GROUP = " group by s.tier_index";

    interface LadderRow {
        String getUserId();

        String getTier();

        Integer getTierIndex();

        Double getBar();

        Double getElitePoints();

        Integer getSettledCount();

        Double getAccuracy();
    }

    interface TierSize {
        Integer getTierIndex();

        Long getPlayers();
    }

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('player-rank'), hashtext(cast(:userId as text)))",
            nativeQuery = true)
    int lockPlayer(@Param("userId") UUID userId);

    @Query(value = "select set_config('plan_cache_mode', 'force_custom_plan', true)", nativeQuery = true)
    String planWithActualValues();

    Optional<PlayerRankSeason> findByUserIdAndSportAndSeasonKey(UUID userId, String sport, String seasonKey);

    List<PlayerRankSeason> findByUserIdAndSport(UUID userId, String sport);

    long countBySportAndSeasonKeyAndTierIndex(String sport, String seasonKey, int tierIndex);

    @Query("select s.userId from PlayerRankSeason s where s.sport = :sport and s.seasonKey = :seasonKey")
    List<UUID> playersOf(@Param("sport") String sport, @Param("seasonKey") String seasonKey);

    @Query("""
            select s.userId from PlayerRankSeason s
            where s.sport = :sport and s.seasonKey = :seasonKey and s.lastSettledAt >= :since
            """)
    List<UUID> playersActiveSince(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                  @Param("since") OffsetDateTime since);

    @Query("""
            select s from PlayerRankSeason s
            where s.sport = :sport and s.seasonKey = :seasonKey and s.elitePoints is not null
            order by floor(s.elitePoints) desc, s.accuracy desc, s.userId
            """)
    List<PlayerRankSeason> elitePool(@Param("sport") String sport, @Param("seasonKey") String seasonKey);

    @Modifying
    @Query("delete from PlayerRankSeason s where s.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);

    default List<LadderRow> ladder(String sport, String seasonKey, Collection<UUID> circle, Collection<UUID> hidden,
                                   int minTier, int maxTier, long skip, int take) {
        return circle == null
                ? ladderOfEveryone(sport, seasonKey, hidden, minTier, maxTier, skip, take)
                : ladderOfCircle(sport, seasonKey, circle, minTier, maxTier, skip, take);
    }

    default Optional<Long> positionOf(String sport, String seasonKey, Collection<UUID> circle, Collection<UUID> hidden,
                                      int minTier, int maxTier, UUID userId) {
        return circle == null
                ? positionAmongEveryone(sport, seasonKey, hidden, minTier, maxTier, userId)
                : positionInCircle(sport, seasonKey, circle, minTier, maxTier, userId);
    }

    default List<TierSize> tierSizes(String sport, String seasonKey, Collection<UUID> circle, Collection<UUID> hidden,
                                     int minTier, int maxTier) {
        return circle == null
                ? tierSizesOfEveryone(sport, seasonKey, hidden, minTier, maxTier)
                : tierSizesOfCircle(sport, seasonKey, circle, minTier, maxTier);
    }

    @Query(value = LADDER_SELECT + SEASON + NOT_HIDDEN + LADDER_PAGE, nativeQuery = true)
    List<LadderRow> ladderOfEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                     @Param("hidden") Collection<UUID> hidden,
                                     @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                     @Param("skip") long skip, @Param("take") int take);

    @Query(value = LADDER_SELECT + SEASON + IN_CIRCLE + LADDER_PAGE, nativeQuery = true)
    List<LadderRow> ladderOfCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                   @Param("players") Collection<UUID> players,
                                   @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                   @Param("skip") long skip, @Param("take") int take);

    @Query(value = POSITION_SELECT + SEASON + NOT_HIDDEN + POSITION_AHEAD, nativeQuery = true)
    Optional<Long> positionAmongEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                         @Param("hidden") Collection<UUID> hidden,
                                         @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                         @Param("userId") UUID userId);

    @Query(value = POSITION_SELECT + SEASON + IN_CIRCLE + POSITION_AHEAD + " and v.user_id in (:players)",
            nativeQuery = true)
    Optional<Long> positionInCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                    @Param("players") Collection<UUID> players,
                                    @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                    @Param("userId") UUID userId);

    @Query(value = TIERS_SELECT + SEASON + NOT_HIDDEN + TIERS_GROUP, nativeQuery = true)
    List<TierSize> tierSizesOfEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                       @Param("hidden") Collection<UUID> hidden,
                                       @Param("minTier") int minTier, @Param("maxTier") int maxTier);

    @Query(value = TIERS_SELECT + SEASON + IN_CIRCLE + TIERS_GROUP, nativeQuery = true)
    List<TierSize> tierSizesOfCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                     @Param("players") Collection<UUID> players,
                                     @Param("minTier") int minTier, @Param("maxTier") int maxTier);
}
