package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BracketPathRepository extends JpaRepository<BracketPathTie, Long> {

    List<BracketPathTie> findBySeasonOrderByPosition(Season season);

    @Modifying
    @Query("delete from BracketPathTie t where t.season = :season")
    int deleteBySeason(@Param("season") Season season);
}
