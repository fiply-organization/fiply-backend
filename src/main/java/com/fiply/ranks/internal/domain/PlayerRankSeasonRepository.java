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

    String STANDING_ORDER = """
            s.tier_index desc, case when s.tier_index >= 0 then floor(s.bar) else s.settled_count end desc,
            s.accuracy desc nulls last, s.user_id""";

    String DAY_ORDER = """
            d.tier_index desc, case when d.tier_index >= 0 then floor(d.bar) else d.settled_count end desc,
            d.accuracy desc nulls last, d.user_id""";

    String SEASON = " where s.sport = :sport and s.season_key = :seasonKey and s.tier_index between :minTier and :maxTier ";

    String IN_CIRCLE = " and s.user_id in (:players) ";

    String LADDER_SELECT = """
            select cast(l.user_id as varchar) as "userId", l.tier as tier, l.bar as bar, l.settled_count as "settledCount",
                   l.accuracy as accuracy, l.position as position, l.place_in_tier as "placeInTier"
            from (
                select s.user_id, s.tier, s.bar, s.settled_count, s.accuracy,
                       row_number() over (order by\s""" + STANDING_ORDER + """
            ) as position,
                       row_number() over (partition by s.tier_index order by\s""" + STANDING_ORDER + """
            ) as place_in_tier
                from player_rank_seasons s""";

    String LADDER_PAGE = """
             ) l
            where l.position between :fromPosition and :toPosition
            order by l.position""";

    String POSITION_SELECT = """
            select l.position
            from (
                select s.user_id, row_number() over (order by\s""" + STANDING_ORDER + """
            ) as position
                from player_rank_seasons s""";

    String POSITION_OF = " ) l where l.user_id = :userId";

    String SIZE_SELECT = """
            select count(*) as ranked, count(*) filter (where s.tier_index < 0) as unranked
            from player_rank_seasons s""";

    String PREVIOUS_SELECT = """
            select cast(p.user_id as varchar) as "userId", p.position as position
            from (
                select d.user_id, row_number() over (order by\s""" + DAY_ORDER + """
            ) as position
                from (
                    select latest.* from (
                        select distinct on (r.user_id) r.user_id, r.tier_index, r.bar, r.settled_count, r.accuracy
                        from rank_days r
                        where r.sport = :sport and r.season_key = :seasonKey and r.day < :today""";

    String PREVIOUS_PAGE = """
                        order by r.user_id, r.day desc
                    ) latest
                    where latest.tier_index between :minTier and :maxTier
                ) d
            ) p
            where p.user_id in (:pageUsers)""";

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

    @Query(value = "select set_config('plan_cache_mode', 'force_custom_plan', true)", nativeQuery = true)
    String planWithActualValues();

    Optional<PlayerRankSeason> findByUserIdAndSportAndSeasonKey(UUID userId, String sport, String seasonKey);

    List<PlayerRankSeason> findByUserIdAndSport(UUID userId, String sport);

    @Modifying
    @Query("delete from PlayerRankSeason s where s.userId = :userId")
    int deleteAllOf(@Param("userId") UUID userId);

    default List<LadderRow> ladder(String sport, String seasonKey, Collection<UUID> circle, int minTier, int maxTier,
                                   long fromPosition, long toPosition) {
        return circle == null
                ? ladderOfEveryone(sport, seasonKey, minTier, maxTier, fromPosition, toPosition)
                : ladderOfCircle(sport, seasonKey, circle, minTier, maxTier, fromPosition, toPosition);
    }

    default Optional<Long> positionOf(String sport, String seasonKey, Collection<UUID> circle, int minTier,
                                      int maxTier, UUID userId) {
        return circle == null
                ? positionAmongEveryone(sport, seasonKey, minTier, maxTier, userId)
                : positionInCircle(sport, seasonKey, circle, minTier, maxTier, userId);
    }

    default LadderSize ladderSize(String sport, String seasonKey, Collection<UUID> circle, int minTier, int maxTier) {
        return circle == null
                ? sizeOfEveryone(sport, seasonKey, minTier, maxTier)
                : sizeOfCircle(sport, seasonKey, circle, minTier, maxTier);
    }

    default List<PreviousPosition> previousPositions(String sport, String seasonKey, LocalDate today,
                                                     Collection<UUID> circle, int minTier, int maxTier,
                                                     Collection<UUID> pageUsers) {
        return circle == null
                ? previousPositionsOfEveryone(sport, seasonKey, today, minTier, maxTier, pageUsers)
                : previousPositionsInCircle(sport, seasonKey, today, circle, minTier, maxTier, pageUsers);
    }

    @Query(value = LADDER_SELECT + SEASON + LADDER_PAGE, nativeQuery = true)
    List<LadderRow> ladderOfEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                     @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                     @Param("fromPosition") long fromPosition, @Param("toPosition") long toPosition);

    @Query(value = LADDER_SELECT + SEASON + IN_CIRCLE + LADDER_PAGE, nativeQuery = true)
    List<LadderRow> ladderOfCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                   @Param("players") Collection<UUID> players,
                                   @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                   @Param("fromPosition") long fromPosition, @Param("toPosition") long toPosition);

    @Query(value = POSITION_SELECT + SEASON + POSITION_OF, nativeQuery = true)
    Optional<Long> positionAmongEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                         @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                         @Param("userId") UUID userId);

    @Query(value = POSITION_SELECT + SEASON + IN_CIRCLE + POSITION_OF, nativeQuery = true)
    Optional<Long> positionInCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                                    @Param("players") Collection<UUID> players,
                                    @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                    @Param("userId") UUID userId);

    @Query(value = SIZE_SELECT + SEASON, nativeQuery = true)
    LadderSize sizeOfEveryone(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                              @Param("minTier") int minTier, @Param("maxTier") int maxTier);

    @Query(value = SIZE_SELECT + SEASON + IN_CIRCLE, nativeQuery = true)
    LadderSize sizeOfCircle(@Param("sport") String sport, @Param("seasonKey") String seasonKey,
                            @Param("players") Collection<UUID> players,
                            @Param("minTier") int minTier, @Param("maxTier") int maxTier);

    @Query(value = PREVIOUS_SELECT + PREVIOUS_PAGE, nativeQuery = true)
    List<PreviousPosition> previousPositionsOfEveryone(@Param("sport") String sport,
                                                       @Param("seasonKey") String seasonKey,
                                                       @Param("today") LocalDate today,
                                                       @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                                       @Param("pageUsers") Collection<UUID> pageUsers);

    @Query(value = PREVIOUS_SELECT + " and r.user_id in (:players) " + PREVIOUS_PAGE, nativeQuery = true)
    List<PreviousPosition> previousPositionsInCircle(@Param("sport") String sport,
                                                     @Param("seasonKey") String seasonKey,
                                                     @Param("today") LocalDate today,
                                                     @Param("players") Collection<UUID> players,
                                                     @Param("minTier") int minTier, @Param("maxTier") int maxTier,
                                                     @Param("pageUsers") Collection<UUID> pageUsers);
}
