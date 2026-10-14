package com.fiply.football.internal.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface HeadToHeadRepository extends JpaRepository<HeadToHeadMatch, Long> {

    @Query("""
            select m from HeadToHeadMatch m
            where m.pair.teamLowApiId = :lowApiId and m.pair.teamHighApiId = :highApiId
              and m.kickoffAt < :before
            order by m.kickoffAt desc
            """)
    List<HeadToHeadMatch> findMeetings(@Param("lowApiId") long lowApiId,
                                       @Param("highApiId") long highApiId,
                                       @Param("before") OffsetDateTime before,
                                       Limit limit);

    @Modifying
    @Query("delete from HeadToHeadMatch m where m.pair = :pair")
    int deleteByPair(@Param("pair") HeadToHeadPair pair);
}
