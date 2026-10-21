package com.fiply.football.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface TeamFormMatchRepository extends JpaRepository<TeamFormMatch, Long> {

    @Query("""
            select m from TeamFormMatch m
            where m.sync.teamApiId = :teamApiId
              and m.kickoffAt < :before
            order by m.kickoffAt desc
            """)
    List<TeamFormMatch> findRecent(@Param("teamApiId") long teamApiId,
                                   @Param("before") OffsetDateTime before,
                                   Limit limit);

    @Query("""
            select m from TeamFormMatch m
            where m.sync.teamApiId = :teamApiId
              and m.leagueApiId = :leagueApiId
              and m.kickoffAt < :before
            order by m.kickoffAt desc
            """)
    List<TeamFormMatch> findRecentInLeague(@Param("teamApiId") long teamApiId,
                                           @Param("leagueApiId") long leagueApiId,
                                           @Param("before") OffsetDateTime before,
                                           Limit limit);

    @Modifying
    @Query("delete from TeamFormMatch m where m.sync = :sync")
    int deleteBySync(@Param("sync") TeamFormSync sync);
}
