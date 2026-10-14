package com.fiply.predictions.internal.domain;

import com.fiply.predictions.PlayerRecordApi;
import com.fiply.shared.game.BetType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface UserPredictionRepository extends JpaRepository<UserPrediction, UUID> {

    List<UserPrediction> findByUserIdAndFixtureApiId(UUID userId, long fixtureApiId);

    List<UserPrediction> findByUserIdAndFixtureApiIdIn(UUID userId, Collection<Long> fixtureApiIds);

    List<UserPrediction> findByFixtureApiId(long fixtureApiId);

    List<UserPrediction> findByUserIdAndLeagueApiIdAndSeasonYear(UUID userId, long leagueApiId, int seasonYear);

    @Query("""
            select distinct new com.fiply.predictions.internal.domain.PendingSeason(p.leagueApiId, p.seasonYear)
            from UserPrediction p
            where p.marketType is not null
              and p.result = com.fiply.predictions.internal.domain.PredictionResult.PENDING
            """)
    List<PendingSeason> findSeasonsAwaitingSettlement();

    List<UserPrediction> findByLeagueApiIdAndSeasonYear(long leagueApiId, int seasonYear);

    @Query("select p from UserPrediction p where p.userId = :userId and p.marketType is not null")
    List<UserPrediction> findSeasonPicksByUser(@Param("userId") UUID userId);

    List<UserPrediction> findByFixtureApiIdAndUserIdIn(long fixtureApiId, Collection<UUID> userIds);

    List<UserPrediction> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    @Query("select distinct p.userId from UserPrediction p where p.fixtureApiId = :fixtureApiId")
    Set<UUID> findBettorsOfFixture(@Param("fixtureApiId") long fixtureApiId);

    @Query(value = "select 1 from pg_advisory_xact_lock(hashtext('points-settlement'))", nativeQuery = true)
    int lockPointsSettlement();

    @Query("""
            select distinct p.userId from UserPrediction p
            where p.settledAt is not null and p.userId > :after
            order by p.userId
            """)
    List<UUID> findSettledPlayersAfter(@Param("after") UUID after, Limit limit);

    @Query("""
            select new com.fiply.predictions.internal.domain.UserPointsTotal(
                       p.userId, coalesce(sum(p.globalPoints), 0))
            from UserPrediction p
            where p.userId in :userIds
            group by p.userId
            """)
    List<UserPointsTotal> sumGlobalPointsByUserIds(@Param("userIds") Collection<UUID> userIds);

    @Query("""
            select distinct p.userId from UserPrediction p
            where p.userId in :userIds
              and p.settledAt is not null
              and (p.fixtureApiId is null or p.fixtureApiId <> :fixtureApiId)
            """)
    Set<UUID> findUsersSettledOutsideFixture(@Param("userIds") Collection<UUID> userIds,
                                             @Param("fixtureApiId") long fixtureApiId);

    @Query("""
            select new com.fiply.predictions.internal.domain.SettledBetRow(
                p.id, p.betType, p.globalPoints, p.maxPoints, p.settledAt)
            from UserPrediction p
            where p.userId = :userId
              and p.fixtureApiId is not null
              and p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                               com.fiply.predictions.internal.domain.PredictionResult.LOST)
              and p.settledAt is not null
              and p.maxPoints > 0
              and p.kickoffAt >= :kickoffFrom and p.kickoffAt < :kickoffTo
            order by p.settledAt, p.id
            """)
    List<SettledBetRow> findSettledMatchBets(@Param("userId") UUID userId,
                                             @Param("kickoffFrom") OffsetDateTime kickoffFrom,
                                             @Param("kickoffTo") OffsetDateTime kickoffTo);

    @Query("""
            select count(distinct p.fixtureApiId)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
              and (:anyStart = true or p.kickoffAt <= :startedBy)
            """)
    long countHistoryMatches(@Param("userId") UUID userId,
                             @Param("anyLeague") boolean anyLeague,
                             @Param("leagueApiId") long leagueApiId,
                             @Param("anySeason") boolean anySeason,
                             @Param("seasonYear") int seasonYear,
                             @Param("anyStart") boolean anyStart,
                             @Param("startedBy") OffsetDateTime startedBy);

    @Query("""
            select new com.fiply.predictions.internal.domain.HistoryEntry(p.fixtureApiId, p.kickoffAt)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
              and (:anyStart = true or p.kickoffAt <= :startedBy)
            group by p.fixtureApiId, p.kickoffAt
            order by p.kickoffAt desc, p.fixtureApiId desc
            """)
    List<HistoryEntry> findHistoryPage(@Param("userId") UUID userId,
                                       @Param("anyLeague") boolean anyLeague,
                                       @Param("leagueApiId") long leagueApiId,
                                       @Param("anySeason") boolean anySeason,
                                       @Param("seasonYear") int seasonYear,
                                       @Param("anyStart") boolean anyStart,
                                       @Param("startedBy") OffsetDateTime startedBy,
                                       Limit limit);

    @Query("""
            select new com.fiply.predictions.internal.domain.HistoryEntry(p.fixtureApiId, p.kickoffAt)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
              and (:anyStart = true or p.kickoffAt <= :startedBy)
              and (p.kickoffAt < :before
                   or (p.kickoffAt = :before and p.fixtureApiId < :beforeApiId))
            group by p.fixtureApiId, p.kickoffAt
            order by p.kickoffAt desc, p.fixtureApiId desc
            """)
    List<HistoryEntry> findHistoryPageBefore(@Param("userId") UUID userId,
                                             @Param("anyLeague") boolean anyLeague,
                                             @Param("leagueApiId") long leagueApiId,
                                             @Param("anySeason") boolean anySeason,
                                             @Param("seasonYear") int seasonYear,
                                             @Param("anyStart") boolean anyStart,
                                             @Param("startedBy") OffsetDateTime startedBy,
                                             @Param("before") OffsetDateTime before,
                                             @Param("beforeApiId") Long beforeApiId,
                                             Limit limit);

    @Query("""
            select count(distinct p.fixtureApiId)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and p.result <> com.fiply.predictions.internal.domain.PredictionResult.PENDING
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
            """)
    long countSettledHistoryMatches(@Param("userId") UUID userId,
                                    @Param("anyLeague") boolean anyLeague,
                                    @Param("leagueApiId") long leagueApiId,
                                    @Param("anySeason") boolean anySeason,
                                    @Param("seasonYear") int seasonYear);

    @Query("""
            select new com.fiply.predictions.internal.domain.HistoryEntry(p.fixtureApiId, p.kickoffAt)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and p.result <> com.fiply.predictions.internal.domain.PredictionResult.PENDING
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
            group by p.fixtureApiId, p.kickoffAt
            order by p.kickoffAt desc, p.fixtureApiId desc
            """)
    List<HistoryEntry> findSettledHistoryPage(@Param("userId") UUID userId,
                                              @Param("anyLeague") boolean anyLeague,
                                              @Param("leagueApiId") long leagueApiId,
                                              @Param("anySeason") boolean anySeason,
                                              @Param("seasonYear") int seasonYear,
                                              Limit limit);

    @Query("""
            select new com.fiply.predictions.internal.domain.HistoryEntry(p.fixtureApiId, p.kickoffAt)
            from UserPrediction p
            where p.userId = :userId and p.fixtureApiId is not null
              and p.result <> com.fiply.predictions.internal.domain.PredictionResult.PENDING
              and (:anyLeague = true or p.fixtureLeagueApiId = :leagueApiId)
              and (:anySeason = true or p.fixtureSeasonYear = :seasonYear)
              and (p.kickoffAt < :before
                   or (p.kickoffAt = :before and p.fixtureApiId < :beforeApiId))
            group by p.fixtureApiId, p.kickoffAt
            order by p.kickoffAt desc, p.fixtureApiId desc
            """)
    List<HistoryEntry> findSettledHistoryPageBefore(@Param("userId") UUID userId,
                                                    @Param("anyLeague") boolean anyLeague,
                                                    @Param("leagueApiId") long leagueApiId,
                                                    @Param("anySeason") boolean anySeason,
                                                    @Param("seasonYear") int seasonYear,
                                                    @Param("before") OffsetDateTime before,
                                                    @Param("beforeApiId") Long beforeApiId,
                                                    Limit limit);

    @Modifying
    @Query("update UserPrediction p set p.kickoffAt = :kickoffAt where p.fixtureApiId = :fixtureApiId")
    int moveKickoff(@Param("fixtureApiId") long fixtureApiId, @Param("kickoffAt") OffsetDateTime kickoffAt);

    @Modifying
    @Query("""
            update UserPrediction p set p.heldAt = :heldAt
            where p.fixtureApiId = :fixtureApiId
              and p.result = com.fiply.predictions.internal.domain.PredictionResult.PENDING
              and p.heldAt is null
            """)
    int holdPendingOfFixture(@Param("fixtureApiId") long fixtureApiId, @Param("heldAt") OffsetDateTime heldAt);

    @Modifying
    @Query("""
            delete from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.heldAt is not null
              and p.result = com.fiply.predictions.internal.domain.PredictionResult.PENDING
            """)
    int deleteHeldOfFixture(@Param("fixtureApiId") long fixtureApiId);

    @Query("""
            select distinct p.userId from UserPrediction p
            where p.fixtureApiId = :fixtureApiId and p.heldAt = :heldAt
            """)
    Set<UUID> findUsersHeldAt(@Param("fixtureApiId") long fixtureApiId, @Param("heldAt") OffsetDateTime heldAt);

    @Query("""
            select new com.fiply.predictions.PlayerRecordApi$PlayerRecord(
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then 1L else 0L end), 0L),
                coalesce(sum(case when p.outcome = com.fiply.shared.game.PredictionOutcome.EXACT_HIT
                                  then 1L else 0L end), 0L),
                coalesce(sum(case when p.marketType is not null
                                   and p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
                                  then 1L else 0L end), 0L),
                coalesce(sum(p.globalPoints), 0L))
            from UserPrediction p
            where p.userId = :userId
            """)
    PlayerRecordApi.PlayerRecord recordOf(@Param("userId") UUID userId);

    @Query("""
            select new com.fiply.predictions.internal.domain.UserTally(
                p.userId,
                coalesce(sum(p.globalPoints), 0L),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then p.maxPoints else 0 end), 0L))
            from UserPrediction p
            where p.userId in :userIds
              and concat(cast(coalesce(p.fixtureLeagueApiId, p.leagueApiId) as String), ':',
                         cast(coalesce(p.fixtureSeasonYear, p.seasonYear) as String)) in :seasonKeys
              and p.settledAt is not null
              and (:allTime = true or p.settledAt < :settledBefore)
            group by p.userId
            """)
    List<UserTally> tallySeasons(@Param("userIds") Collection<UUID> userIds,
                                       @Param("seasonKeys") Collection<String> seasonKeys,
                                       @Param("allTime") boolean allTime,
                                       @Param("settledBefore") OffsetDateTime settledBefore);

    @Query("""
            select new com.fiply.predictions.internal.domain.UserSeasonPoints(
                p.userId,
                coalesce(p.fixtureLeagueApiId, p.leagueApiId),
                coalesce(p.fixtureSeasonYear, p.seasonYear),
                coalesce(sum(p.globalPoints), 0L))
            from UserPrediction p
            where p.userId in :userIds
              and concat(cast(coalesce(p.fixtureLeagueApiId, p.leagueApiId) as String), ':',
                         cast(coalesce(p.fixtureSeasonYear, p.seasonYear) as String)) in :seasonKeys
              and p.settledAt is not null
            group by p.userId, coalesce(p.fixtureLeagueApiId, p.leagueApiId),
                     coalesce(p.fixtureSeasonYear, p.seasonYear)
            """)
    List<UserSeasonPoints> sumPointsPerSeason(@Param("userIds") Collection<UUID> userIds,
                                              @Param("seasonKeys") Collection<String> seasonKeys);

    @Query("""
            select new com.fiply.predictions.internal.domain.UserTally(
                p.userId,
                coalesce(sum(p.globalPoints), 0L),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then p.maxPoints else 0 end), 0L))
            from UserPrediction p
            where p.userId in :userIds and p.settledAt is not null
            group by p.userId
            """)
    List<UserTally> tallyLifetime(@Param("userIds") Collection<UUID> userIds);

    @Query("""
            select new com.fiply.predictions.internal.domain.PredictionTally(
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then 1L else 0L end), 0L),
                coalesce(sum(p.globalPoints), 0L),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then p.maxPoints else 0 end), 0L))
            from UserPrediction p
            where p.userId = :userId
            """)
    PredictionTally tallyByUser(@Param("userId") UUID userId);

    @Query(value = """
            with matches as (
                select p.fixture_api_id, min(p.kickoff_at) as kickoff_at, sum(p.global_points) as points
                from user_predictions p
                where p.user_id = :userId
                  and p.fixture_api_id is not null
                  and p.result in ('WON', 'LOST')
                group by p.fixture_api_id
            ),
            runs as (
                select points > 0 as scored,
                       count(*) filter (where points = 0)
                           over (order by kickoff_at, fixture_api_id) as run
                from matches
            )
            select coalesce(max(streak_length), 0)
            from (select count(*) as streak_length from runs where scored group by run) streaks
            """, nativeQuery = true)
    int longestPointsStreak(@Param("userId") UUID userId);

    @Query(value = """
            with matches as (
                select p.fixture_api_id, min(p.kickoff_at) as kickoff_at, sum(p.global_points) as points
                from user_predictions p
                where p.user_id = :userId
                  and p.fixture_api_id is not null
                  and p.result in ('WON', 'LOST')
                  and p.kickoff_at >= :kickoffFrom and p.kickoff_at < :kickoffTo
                group by p.fixture_api_id
            ),
            runs as (
                select points > 0 as scored,
                       count(*) filter (where points = 0)
                           over (order by kickoff_at, fixture_api_id) as run
                from matches
            )
            select coalesce(max(streak_length), 0)
            from (select count(*) as streak_length from runs where scored group by run) streaks
            """, nativeQuery = true)
    int longestPointsStreakBetween(@Param("userId") UUID userId,
                                   @Param("kickoffFrom") OffsetDateTime kickoffFrom,
                                   @Param("kickoffTo") OffsetDateTime kickoffTo);

    @Query("""
            select new com.fiply.predictions.internal.domain.GroupedTally(
                p.fixtureLeagueApiId,
                count(p),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then 1L else 0L end), 0L),
                coalesce(sum(p.globalPoints), 0L),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then p.maxPoints else 0 end), 0L))
            from UserPrediction p
            where p.userId = :userId and p.fixtureLeagueApiId is not null
            group by p.fixtureLeagueApiId
            """)
    List<GroupedTally> tallyByFixtureCompetition(@Param("userId") UUID userId);

    @Query("""
            select new com.fiply.predictions.internal.domain.GroupedTally(
                p.leagueApiId,
                count(p),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then 1L else 0L end), 0L),
                coalesce(sum(p.globalPoints), 0L),
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then p.maxPoints else 0 end), 0L))
            from UserPrediction p
            where p.userId = :userId and p.leagueApiId is not null
            group by p.leagueApiId
            """)
    List<GroupedTally> tallyByLeague(@Param("userId") UUID userId);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$ExactScore(
                p.predictedHomeGoals, p.predictedAwayGoals, count(p))
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = com.fiply.shared.game.BetType.EXACT_SCORE
            group by p.predictedHomeGoals, p.predictedAwayGoals
            order by count(p) desc, p.predictedHomeGoals asc, p.predictedAwayGoals asc
            """)
    List<PickCounts.ExactScore> countExactScorePicks(@Param("fixtureApiId") long fixtureApiId);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$Player(
                p.predictedPlayerApiId, count(p))
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = :type
            group by p.predictedPlayerApiId
            order by count(p) desc, p.predictedPlayerApiId asc
            """)
    List<PickCounts.Player> countPlayerPicks(@Param("fixtureApiId") long fixtureApiId, @Param("type") BetType type);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$SeasonCandidate(
                p.marketType,
                coalesce(p.predictedTeamApiId, p.predictedPlayerApiId),
                count(p))
            from UserPrediction p
            where p.leagueApiId = :leagueApiId
              and p.seasonYear = :seasonYear
              and p.marketType is not null
            group by p.marketType, coalesce(p.predictedTeamApiId, p.predictedPlayerApiId)
            order by count(p) desc, coalesce(p.predictedTeamApiId, p.predictedPlayerApiId) asc
            """)
    List<PickCounts.SeasonCandidate> countSeasonPicks(@Param("leagueApiId") long leagueApiId,
                                                      @Param("seasonYear") int seasonYear);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$Cards(
                p.predictedCardsBucket, count(p))
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = com.fiply.shared.game.BetType.CARDS
            group by p.predictedCardsBucket
            order by count(p) desc, p.predictedCardsBucket asc
            """)
    List<PickCounts.Cards> countCardsPicks(@Param("fixtureApiId") long fixtureApiId);
}
