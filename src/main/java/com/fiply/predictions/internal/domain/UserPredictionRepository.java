package com.fiply.predictions.internal.domain;

import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PlayerRecordApi;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;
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

    @Query("""
            select new com.fiply.predictions.internal.domain.ScoredPrediction(
                       p.id, p.userId, p.outcome, p.globalPoints, p.maxPoints)
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
            """)
    List<ScoredPrediction> findScoresByFixtureApiId(@Param("fixtureApiId") long fixtureApiId);

    @Modifying
    @Query("""
            update UserPrediction p
            set p.outcome = :outcome, p.result = :result, p.globalPoints = :globalPoints, p.maxPoints = :maxPoints,
                p.settledAt = coalesce(p.settledAt, :now), p.updatedAt = :now
            where p.id in :ids
            """)
    int applyScoring(@Param("ids") Collection<UUID> ids, @Param("outcome") PredictionOutcome outcome,
                     @Param("result") PredictionResult result, @Param("globalPoints") int globalPoints,
                     @Param("maxPoints") int maxPoints, @Param("now") OffsetDateTime now);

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

    List<UserPrediction> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    @Query("select distinct p.userId from UserPrediction p where p.fixtureApiId = :fixtureApiId")
    Set<UUID> findBettorsOfFixture(@Param("fixtureApiId") long fixtureApiId);

    @Query("""
            select new com.fiply.predictions.internal.domain.ScorePickRow(
                p.userId, p.predictedHomeGoals, p.predictedAwayGoals)
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = com.fiply.shared.game.BetType.EXACT_SCORE
              and p.predictedHomeGoals is not null
              and p.predictedAwayGoals is not null
            """)
    List<ScorePickRow> findScorePicks(@Param("fixtureApiId") long fixtureApiId);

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
            select new com.fiply.predictions.internal.domain.SettledBetRow(
                p.id, p.betType, p.globalPoints, p.maxPoints,
                case when p.result = com.fiply.predictions.internal.domain.PredictionResult.WON then true else false end,
                p.settledAt)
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
                count(case when p.betType = com.fiply.shared.game.BetType.SCORER
                            and p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
                            and p.predictedPlayerApiId is not null then 1 end),
                count(case when p.outcome = com.fiply.shared.game.PredictionOutcome.EXACT_HIT then 1 end),
                count(case when p.betType = com.fiply.shared.game.BetType.ASSIST
                            and p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
                            and p.predictedPlayerApiId is not null then 1 end),
                count(case when p.betType = com.fiply.shared.game.BetType.CARDS
                            and p.result = com.fiply.predictions.internal.domain.PredictionResult.WON then 1 end),
                count(distinct case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                      com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                    then p.fixtureApiId end))
            from UserPrediction p
            where p.userId = :userId and p.scope = com.fiply.shared.game.PredictionScope.MATCH
            """)
    PlayerRecordApi.PlayerRecord recordOf(@Param("userId") UUID userId);

    @Query("""
            select count(distinct p.fixtureApiId) from UserPrediction p
            where p.userId = :userId and p.scope = com.fiply.shared.game.PredictionScope.MATCH
              and p.kickoffAt >= :from and p.kickoffAt < :until and p.globalPoints > 0
            """)
    long countMatchesWithPoints(@Param("userId") UUID userId, @Param("from") OffsetDateTime from,
                                @Param("until") OffsetDateTime until);

    @Query("""
            select count(p) from UserPrediction p
            where p.userId = :userId and p.betType = com.fiply.shared.game.BetType.SCORER
              and p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
              and p.predictedPlayerApiId is not null
              and p.kickoffAt >= :from and p.kickoffAt < :until
            """)
    long countScorersHit(@Param("userId") UUID userId, @Param("from") OffsetDateTime from,
                         @Param("until") OffsetDateTime until);

    @Query("""
            select new com.fiply.predictions.internal.domain.PredictionTally(
                coalesce(sum(case when p.result in (com.fiply.predictions.internal.domain.PredictionResult.WON,
                                                    com.fiply.predictions.internal.domain.PredictionResult.LOST)
                                  then 1L else 0L end), 0L),
                coalesce(sum(case when p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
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
                coalesce(sum(case when p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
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
                coalesce(sum(case when p.result = com.fiply.predictions.internal.domain.PredictionResult.WON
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
              and p.userId not in :hidden
            group by p.predictedHomeGoals, p.predictedAwayGoals
            order by count(p) desc, p.predictedHomeGoals asc, p.predictedAwayGoals asc
            """)
    List<PickCounts.ExactScore> countExactScorePicks(@Param("fixtureApiId") long fixtureApiId,
                                                     @Param("hidden") Collection<UUID> hidden);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$Player(
                p.predictedPlayerApiId, count(p))
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = :type
              and p.userId not in :hidden
            group by p.predictedPlayerApiId
            order by count(p) desc, p.predictedPlayerApiId asc
            """)
    List<PickCounts.Player> countPlayerPicks(@Param("fixtureApiId") long fixtureApiId, @Param("type") BetType type,
                                             @Param("hidden") Collection<UUID> hidden);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$SeasonCandidate(
                p.marketType,
                coalesce(p.predictedTeamApiId, p.predictedPlayerApiId),
                count(p))
            from UserPrediction p
            where p.leagueApiId = :leagueApiId
              and p.seasonYear = :seasonYear
              and p.marketType is not null
              and p.userId not in :hidden
            group by p.marketType, coalesce(p.predictedTeamApiId, p.predictedPlayerApiId)
            order by count(p) desc, coalesce(p.predictedTeamApiId, p.predictedPlayerApiId) asc
            """)
    List<PickCounts.SeasonCandidate> countSeasonPicks(@Param("leagueApiId") long leagueApiId,
                                                      @Param("seasonYear") int seasonYear,
                                                      @Param("hidden") Collection<UUID> hidden);

    @Query("""
            select new com.fiply.predictions.internal.domain.PickCounts$Cards(
                p.predictedCardsBucket, count(p))
            from UserPrediction p
            where p.fixtureApiId = :fixtureApiId
              and p.betType = com.fiply.shared.game.BetType.CARDS
              and p.userId not in :hidden
            group by p.predictedCardsBucket
            order by count(p) desc, p.predictedCardsBucket asc
            """)
    List<PickCounts.Cards> countCardsPicks(@Param("fixtureApiId") long fixtureApiId,
                                           @Param("hidden") Collection<UUID> hidden);

    @Query("""
            select new com.fiply.predictions.OpenMatchBets(p.fixtureApiId, count(p))
            from UserPrediction p
            where p.fixtureApiId is not null
              and p.result = com.fiply.predictions.internal.domain.PredictionResult.PENDING
              and p.heldAt is null
              and p.kickoffAt < :kickoffBefore
            group by p.fixtureApiId
            order by min(p.kickoffAt)
            """)
    List<OpenMatchBets> findOpenMatchBets(@Param("kickoffBefore") OffsetDateTime kickoffBefore, Limit limit);
}
