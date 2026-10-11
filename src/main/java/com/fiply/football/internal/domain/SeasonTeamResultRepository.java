package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SeasonTeamResultRepository extends JpaRepository<SeasonTeamResult, Long> {

    List<SeasonTeamResult> findBySeason(Season season);

    @Modifying
    @Query("delete from SeasonTeamResult r where r.season = :season")
    int deleteBySeason(@Param("season") Season season);
}
