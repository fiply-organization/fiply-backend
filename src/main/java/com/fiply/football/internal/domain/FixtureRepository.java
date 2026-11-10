package com.fiply.football.internal.domain;

import com.fiply.football.FixtureStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface FixtureRepository extends JpaRepository<Fixture, Long> {

    Optional<Fixture> findByApiId(Long apiId);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league
            where f.apiId = :apiId
            """)
    Optional<Fixture> findDetailedByApiId(@Param("apiId") Long apiId);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league l
            where l.apiId = :leagueApiId and f.kickoffAt >= :from and f.kickoffAt < :to
            order by f.kickoffAt, f.apiId
            """)
    List<Fixture> findByLeagueAndKickoffRange(@Param("leagueApiId") Long leagueApiId,
                                              @Param("from") OffsetDateTime from,
                                              @Param("to") OffsetDateTime to);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league l
            where f.kickoffAt >= :from and f.kickoffAt < :to
            order by l.apiId, f.kickoffAt, f.apiId
            """)
    List<Fixture> findByKickoffRange(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league l
            where l.apiId = :leagueApiId and s.year = :seasonYear
              and f.status in (com.fiply.football.FixtureStatus.LIVE, com.fiply.football.FixtureStatus.FINISHED,
                               com.fiply.football.FixtureStatus.ABANDONED)
              and (:fromStart = true or f.kickoffAt < :before
                   or (f.kickoffAt = :before and f.apiId < :beforeApiId))
            order by f.kickoffAt desc, f.apiId desc
            """)
    List<Fixture> findStartedPage(@Param("leagueApiId") Long leagueApiId,
                                   @Param("seasonYear") Integer seasonYear,
                                   @Param("fromStart") boolean fromStart,
                                   @Param("before") OffsetDateTime before,
                                   @Param("beforeApiId") Long beforeApiId,
                                   Limit limit);

    @Query("""
            select count(f) from Fixture f
            where f.season.league.apiId = :leagueApiId and f.season.year = :seasonYear
              and f.status in (com.fiply.football.FixtureStatus.LIVE, com.fiply.football.FixtureStatus.FINISHED,
                               com.fiply.football.FixtureStatus.ABANDONED)
            """)
    long countStarted(@Param("leagueApiId") Long leagueApiId, @Param("seasonYear") Integer seasonYear);

    @Query("select min(f.kickoffAt) from Fixture f where f.season = :season")
    Optional<OffsetDateTime> findEarliestKickoff(@Param("season") Season season);

    @Query("""
            select new com.fiply.football.internal.domain.SeasonKickoffSpan(
                f.season.id,
                min(f.kickoffAt),
                max(f.kickoffAt),
                sum(case when f.status not in (com.fiply.football.FixtureStatus.FINISHED,
                                               com.fiply.football.FixtureStatus.CANCELLED) then 1L else 0L end))
            from Fixture f
            where f.season in :seasons
            group by f.season.id
            """)
    List<SeasonKickoffSpan> findKickoffSpans(@Param("seasons") Collection<Season> seasons);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            where f.season = :season
              and f.status = com.fiply.football.FixtureStatus.FINISHED
              and lower(f.round) like '%final%'
            order by f.kickoffAt desc
            """)
    List<Fixture> findFinishedFinalCandidates(@Param("season") Season season);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            where f.season = :season and f.round is not null
            order by f.kickoffAt, f.apiId
            """)
    List<Fixture> findSeasonFixturesWithTeams(@Param("season") Season season);

    @Query("""
            select new com.fiply.football.internal.domain.SeasonRoundKickoff(f.season.id, f.round, f.kickoffAt, f.status)
            from Fixture f
            where f.season in :seasons
              and f.round is not null
            """)
    List<SeasonRoundKickoff> findRoundSchedules(@Param("seasons") Collection<Season> seasons);

    @Query("""
            select new com.fiply.football.internal.domain.RoundTally(
                f.season.id,
                f.round,
                count(f),
                sum(case when f.status in (com.fiply.football.FixtureStatus.FINISHED,
                                           com.fiply.football.FixtureStatus.CANCELLED) then 1L else 0L end),
                min(case when f.status not in (com.fiply.football.FixtureStatus.FINISHED,
                                               com.fiply.football.FixtureStatus.CANCELLED) then f.kickoffAt end),
                max(f.kickoffAt))
            from Fixture f
            where f.season in :seasons
              and f.round is not null
            group by f.season.id, f.round
            """)
    List<RoundTally> findRoundTallies(@Param("seasons") Collection<Season> seasons);

    @Query("""
            select f from Fixture f
            where f.kickoffAt >= :notBefore
              and (f.status = :live or (f.status = :upcoming and f.kickoffAt <= :now))
            """)
    List<Fixture> findLivePollCandidates(@Param("live") FixtureStatus live,
                                         @Param("upcoming") FixtureStatus upcoming,
                                         @Param("now") OffsetDateTime now,
                                         @Param("notBefore") OffsetDateTime notBefore);

    @Query("""
            select f.apiId from Fixture f
            where f.apiId in :apiIds
              and f.kickoffAt >= :notBefore
              and (f.status = :live or (f.status = :upcoming and f.kickoffAt <= :now))
            """)
    Set<Long> findLivePolledAmong(@Param("apiIds") Collection<Long> apiIds,
                                  @Param("live") FixtureStatus live,
                                  @Param("upcoming") FixtureStatus upcoming,
                                  @Param("now") OffsetDateTime now,
                                  @Param("notBefore") OffsetDateTime notBefore);

    @Query("""
            select f from Fixture f
            where f.kickoffAt < :notBefore
              and (f.status = :live or f.status = :upcoming)
            order by f.kickoffAt
            """)
    List<Fixture> findStaleUnsettled(@Param("live") FixtureStatus live,
                                     @Param("upcoming") FixtureStatus upcoming,
                                     @Param("notBefore") OffsetDateTime notBefore,
                                     Limit limit);

    List<Fixture> findByStatusAndFinishedAnnouncedAtAfter(FixtureStatus status, OffsetDateTime after);

    @Query("""
            select distinct l.apiId from Fixture f
            join f.season s
            join s.league l
            where l.apiId in :leagueApiIds
              and ((f.kickoffAt >= :from and f.kickoffAt < :to)
                or f.status = com.fiply.football.FixtureStatus.LIVE
                or f.finishedAnnouncedAt > :announcedAfter)
            """)
    Set<Long> findLeaguesInPlayAround(@Param("leagueApiIds") Collection<Long> leagueApiIds,
                                      @Param("from") OffsetDateTime from,
                                      @Param("to") OffsetDateTime to,
                                      @Param("announcedAfter") OffsetDateTime announcedAfter);

    List<Fixture> findByStatusAndKickoffAtBefore(FixtureStatus status, OffsetDateTime before);

    @Query("""
            select case when count(f) > 0 then true else false end from Fixture f
            where f.season = :season
              and (f.status = com.fiply.football.FixtureStatus.LIVE
                   or (f.status = com.fiply.football.FixtureStatus.FINISHED and f.finishedAnnouncedAt > :since))
            """)
    boolean hasMatchMovingTheTable(@Param("season") Season season, @Param("since") OffsetDateTime since);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league
            where f.status = :finished
              and (f.homeTeam = :team or f.awayTeam = :team)
              and f.kickoffAt < :before
            order by f.kickoffAt desc
            """)
    List<Fixture> findRecentByTeam(@Param("team") Team team,
                                   @Param("finished") FixtureStatus finished,
                                   @Param("before") OffsetDateTime before,
                                   Limit limit);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league l
            where f.status = :finished
              and (f.homeTeam = :team or f.awayTeam = :team)
              and l.apiId = :leagueApiId
              and f.kickoffAt < :before
            order by f.kickoffAt desc
            """)
    List<Fixture> findRecentByTeamAndLeague(@Param("team") Team team,
                                            @Param("leagueApiId") long leagueApiId,
                                            @Param("finished") FixtureStatus finished,
                                            @Param("before") OffsetDateTime before,
                                            Limit limit);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league
            where f.status = :finished
              and ((f.homeTeam = :one and f.awayTeam = :other)
                or (f.homeTeam = :other and f.awayTeam = :one))
              and f.kickoffAt < :before
            order by f.kickoffAt desc
            """)
    List<Fixture> findHeadToHead(@Param("one") Team one,
                                 @Param("other") Team other,
                                 @Param("finished") FixtureStatus finished,
                                 @Param("before") OffsetDateTime before,
                                 Limit limit);

    @Query("""
            select f.apiId from Fixture f
            where f.season.coversFixtureStatistics = true
              and f.status = :finished
              and (f.finishedAnnouncedAt >= :justFinished
                or (f.finishedAnnouncedAt >= :revisitFrom and f.finishedAnnouncedAt < :revisitTo))
            """)
    List<Long> findStatisticsCandidates(@Param("finished") FixtureStatus finished,
                                        @Param("justFinished") OffsetDateTime justFinished,
                                        @Param("revisitFrom") OffsetDateTime revisitFrom,
                                        @Param("revisitTo") OffsetDateTime revisitTo);

    @Query("""
            select f.apiId from Fixture f
            where f.kickoffAt >= :from and f.kickoffAt < :to
              and f.status in (:statuses)
              and f.season.coversLineups = true
            order by f.kickoffAt
            """)
    List<Long> findLineupCandidates(@Param("from") OffsetDateTime from,
                                    @Param("to") OffsetDateTime to,
                                    @Param("statuses") Collection<FixtureStatus> statuses);

    @Query("""
            select f.apiId from Fixture f
            where f.kickoffAt >= :from and f.kickoffAt < :to
              and f.status in (:statuses)
              and f.season.coversPredictions = true
            order by f.kickoffAt
            """)
    List<Long> findPredictionCandidates(@Param("from") OffsetDateTime from,
                                        @Param("to") OffsetDateTime to,
                                        @Param("statuses") Collection<FixtureStatus> statuses);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            where f.kickoffAt >= :from and f.kickoffAt < :to
              and f.status in (:statuses)
            order by f.kickoffAt
            """)
    List<Fixture> findHeadToHeadCandidates(@Param("from") OffsetDateTime from,
                                           @Param("to") OffsetDateTime to,
                                           @Param("statuses") Collection<FixtureStatus> statuses);

    @Query("""
            select f.apiId from Fixture f
            where f.status = :finished
              and f.kickoffAt >= :notBefore
              and f.season.coversLineups = true
              and not exists (select 1 from FixtureLineup l where l.fixture = f)
            order by f.kickoffAt desc
            """)
    List<Long> findFinishedWithoutLineups(@Param("finished") FixtureStatus finished,
                                          @Param("notBefore") OffsetDateTime notBefore,
                                          Limit limit);

    @Query("""
            select f from Fixture f
            where f.status = :finished
              and f.finishedAnnouncedAt is null
              and f.kickoffAt < :before
            order by f.kickoffAt desc
            """)
    List<Fixture> findFinishedNeverAnnounced(@Param("finished") FixtureStatus finished,
                                             @Param("before") OffsetDateTime before,
                                             Limit limit);

    @Query("""
            select new com.fiply.football.internal.domain.MissingFixtureDetails(f.apiId,
                case when s.coversFixtureStatistics = true
                      and not exists (select 1 from FixtureStatistic st where st.fixture = f) then true else false end,
                case when s.coversLineups = true
                      and not exists (select 1 from FixtureLineup l where l.fixture = f) then true else false end)
            from Fixture f
            join f.season s
            where f.status = :finished
              and f.detailsBackfilledAt is null
              and f.kickoffAt < :before
              and ((s.coversFixtureStatistics = true
                    and not exists (select 1 from FixtureStatistic st where st.fixture = f))
                or (s.coversLineups = true
                    and not exists (select 1 from FixtureLineup l where l.fixture = f)))
            order by f.kickoffAt desc
            """)
    List<MissingFixtureDetails> findFinishedMissingDetails(@Param("finished") FixtureStatus finished,
                                                           @Param("before") OffsetDateTime before,
                                                           Limit limit);

    @Query("""
            select f.apiId from Fixture f
            where exists (select 1 from FixtureLineup l where l.fixture = f and (l.kitCheckedAt is null
                    or (f.status = :finished and l.outfieldShirtColor is null and l.kitCheckedAt < f.kickoffAt + 4 day)))
            order by f.kickoffAt desc
            """)
    List<Long> findWithUncheckedKits(@Param("finished") FixtureStatus finished, Limit limit);

    @Modifying
    @Transactional
    @Query("update Fixture f set f.detailsBackfilledAt = :at where f.apiId = :apiId")
    void markDetailsBackfilled(@Param("apiId") long apiId, @Param("at") OffsetDateTime at);

    @Query("""
            select f from Fixture f
            join fetch f.homeTeam
            join fetch f.awayTeam
            join fetch f.season s
            join fetch s.league
            where f.apiId in :apiIds
            """)
    List<Fixture> findDetailedByApiIds(@Param("apiIds") Collection<Long> apiIds);

    boolean existsBySeasonAndStatusIn(Season season, Collection<FixtureStatus> statuses);

    boolean existsBySeason(Season season);

    @Query("""
            select t.apiId from Team t
            where exists (select 1 from Fixture f
                          where f.season = :season
                            and f.status in :statuses
                            and (f.homeTeam = t or f.awayTeam = t))
            """)
    Set<Long> findTeamApiIdsWithFixtureIn(@Param("season") Season season,
                                          @Param("statuses") Collection<FixtureStatus> statuses);
}
