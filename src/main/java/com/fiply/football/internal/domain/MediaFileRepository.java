package com.fiply.football.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MediaFileRepository extends JpaRepository<MediaFile, Long> {

    @Query(value = """
            SELECT url FROM (
                SELECT logo AS url FROM teams
                UNION SELECT logo FROM leagues
                UNION SELECT country_flag FROM leagues
                UNION SELECT league_logo FROM head_to_head_matches
                UNION SELECT league_logo FROM team_form_matches
                UNION SELECT home_team_logo FROM team_form_matches
                UNION SELECT away_team_logo FROM team_form_matches
            ) referenced
            WHERE url IS NOT NULL
              AND NOT EXISTS (SELECT 1 FROM media_files stored WHERE stored.source_url = referenced.url)
            ORDER BY url
            LIMIT :batch
            """, nativeQuery = true)
    List<String> findMissingSourceUrls(@Param("batch") int batch);
}
