package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.FixtureRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/season-markets-seed.sql")
class CoverageGatingIntegrationTest {

    private static final long SEASON_ID = 910001L;
    private static final long FIXTURE_ID = 910001L;
    private static final long FIXTURE_API_ID = 900001L;

    @Autowired
    FixtureRepository fixtureRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void restoreSeed() {
        jdbcTemplate.update("""
                update seasons set covers_lineups = true, covers_fixture_statistics = true, covers_predictions = true
                where id = ?
                """, SEASON_ID);
        jdbcTemplate.update("""
                update fixtures set kickoff_at = now() + interval '7 days', status = 'UPCOMING', api_status = 'NS',
                                    finished_announced_at = null
                where id = ?
                """, FIXTURE_ID);
    }

    private void kickoff(String interval, FixtureStatus status) {
        jdbcTemplate.update("update fixtures set kickoff_at = now() " + interval + ", status = ? where id = ?",
                status.name(), FIXTURE_ID);
    }

    private List<Long> lineupCandidates() {
        OffsetDateTime now = OffsetDateTime.now();
        return fixtureRepository.findLineupCandidates(now.minusHours(1), now.plusHours(1),
                Set.of(FixtureStatus.UPCOMING, FixtureStatus.LIVE));
    }

    private List<Long> predictionCandidates() {
        OffsetDateTime now = OffsetDateTime.now();
        return fixtureRepository.findPredictionCandidates(now, now.plusHours(24), Set.of(FixtureStatus.UPCOMING));
    }

    private List<Long> statisticsCandidates() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime revisit = now.minus(FixtureStatisticsSyncService.REVISIT_AFTER);
        return fixtureRepository.findStatisticsCandidates(FixtureStatus.FINISHED,
                now.minus(FixtureStatisticsSyncService.JUST_FINISHED),
                revisit.minus(FixtureStatisticsSyncService.JUST_FINISHED), revisit);
    }

    private void announcedFinished(String ago) {
        jdbcTemplate.update("""
                update fixtures set kickoff_at = now() - interval '3 hours', status = 'FINISHED',
                                    finished_announced_at = now() - interval '%s'
                where id = ?
                """.formatted(ago), FIXTURE_ID);
    }

    @Test
    void aFinishedMatchHasItsStatisticsReadRightAfterTheWhistleAndOnceMoreAnHourLater() {
        kickoff("- interval '30 minutes'", FixtureStatus.LIVE);
        assertThat(statisticsCandidates())
                .as("a match in play gets its statistics from the live poll's own answer")
                .doesNotContain(FIXTURE_API_ID);

        announcedFinished("2 minutes");
        assertThat(statisticsCandidates()).contains(FIXTURE_API_ID);

        announcedFinished("30 minutes");
        assertThat(statisticsCandidates())
                .as("between the two looks the numbers do not change, so asking every five minutes is waste")
                .doesNotContain(FIXTURE_API_ID);

        announcedFinished("65 minutes");
        assertThat(statisticsCandidates()).contains(FIXTURE_API_ID);

        announcedFinished("90 minutes");
        assertThat(statisticsCandidates()).doesNotContain(FIXTURE_API_ID);
    }

    @Test
    void lineupCandidatesDropASeasonTheProviderDoesNotCover() {
        kickoff("+ interval '10 minutes'", FixtureStatus.UPCOMING);
        assertThat(lineupCandidates()).contains(FIXTURE_API_ID);

        jdbcTemplate.update("update seasons set covers_lineups = false where id = ?", SEASON_ID);

        assertThat(lineupCandidates()).doesNotContain(FIXTURE_API_ID);
    }

    @Test
    void predictionCandidatesDropASeasonTheProviderDoesNotCover() {
        kickoff("+ interval '10 minutes'", FixtureStatus.UPCOMING);
        assertThat(predictionCandidates()).contains(FIXTURE_API_ID);

        jdbcTemplate.update("update seasons set covers_predictions = false where id = ?", SEASON_ID);

        assertThat(predictionCandidates()).doesNotContain(FIXTURE_API_ID);
    }

    @Test
    void statisticsCandidatesDropASeasonTheProviderDoesNotCover() {
        announcedFinished("2 minutes");
        assertThat(statisticsCandidates()).contains(FIXTURE_API_ID);

        jdbcTemplate.update("update seasons set covers_fixture_statistics = false where id = ?", SEASON_ID);

        assertThat(statisticsCandidates()).doesNotContain(FIXTURE_API_ID);
    }

    @Test
    void lineupBackfillPicksUpAFinishedFixtureThatNeverGotOne() {
        kickoff("- interval '2 hours'", FixtureStatus.FINISHED);

        assertThat(backfill()).contains(FIXTURE_API_ID);

        jdbcTemplate.update("update seasons set covers_lineups = false where id = ?", SEASON_ID);

        assertThat(backfill())
                .as("a competition the provider never gives line-ups for must not be retried forever")
                .doesNotContain(FIXTURE_API_ID);
    }

    private List<Long> backfill() {
        return fixtureRepository.findFinishedWithoutLineups(
                FixtureStatus.FINISHED, OffsetDateTime.now().minusDays(3), Limit.of(20));
    }
}
