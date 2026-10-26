package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.internal.domain.MediaFile;
import com.fiply.football.internal.domain.MediaFileRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class MediaFileRepositoryIntegrationTest {

    private static final String HOST = "https://media-test.example/";
    private static final String CREST = HOST + "football/teams/948001.png";
    private static final String STORED_CREST = HOST + "football/teams/948002.png";
    private static final String LOGO = HOST + "football/leagues/948001.png";
    private static final String FLAG = HOST + "flags/zz.svg";

    @Autowired
    MediaFileRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM media_files WHERE source_url LIKE ?", HOST + "%");
        jdbc.update("DELETE FROM teams WHERE api_id IN (948001, 948002, 948003)");
        jdbc.update("DELETE FROM leagues WHERE api_id = 948001");
    }

    @Test
    void findsEveryReferencedImageNotStoredYetOnce() {
        jdbc.update("INSERT INTO teams (api_id, name, logo) VALUES (948001, 'Crest FC', ?), "
                + "(948002, 'Stored FC', ?), (948003, 'Twin FC', ?)", CREST, STORED_CREST, CREST);
        jdbc.update("INSERT INTO leagues (api_id, name, type, logo, country_name, country_flag) "
                + "VALUES (948001, 'Test League', 'League', ?, 'Nowhere', ?)", LOGO, FLAG);
        repository.save(MediaFile.of(STORED_CREST, "football/teams/948002.png", "image/png", 3, "0".repeat(64),
                OffsetDateTime.now()));

        assertThat(repository.findMissingSourceUrls(100_000))
                .filteredOn(url -> url.startsWith(HOST))
                .containsExactlyInAnyOrder(LOGO, CREST, FLAG);
    }
}
