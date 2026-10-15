package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.MissingFixtureDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class MatchDetailsBackfillIntegrationTest {

    private static final OffsetDateTime BEFORE = OffsetDateTime.parse("2026-10-13T10:00:00Z");
    private static final long NOTHING_YET = 930001L;
    private static final long STATISTICS_ONLY = 930002L;
    private static final long COMPLETE = 930003L;
    private static final long TOO_RECENT = 930004L;
    private static final long ALREADY_TRIED = 930005L;
    private static final long STATISTICS_NOT_COVERED = 930006L;

    @Autowired
    FixtureRepository fixtureRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (930001, 930001, 'Backfill League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current, covers_fixture_statistics)
                overriding system value values
                    (930001, 930001, 2026, date '2026-08-01', date '2027-05-31', true, true),
                    (930002, 930001, 2025, date '2025-08-01', date '2026-05-31', false, false)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code)
                overriding system value values (930001, 930001, 'Delta FC', 'DEL'), (930002, 930002, 'Echo FC', 'ECH')
                on conflict (id) do nothing
                """);
        finished(NOTHING_YET, 930001, "2026-10-10 19:00:00+00", null);
        finished(STATISTICS_ONLY, 930001, "2026-10-09 19:00:00+00", null);
        finished(COMPLETE, 930001, "2026-10-08 19:00:00+00", null);
        finished(TOO_RECENT, 930001, "2026-10-14 19:00:00+00", null);
        finished(ALREADY_TRIED, 930001, "2026-10-07 19:00:00+00", "2026-10-12 00:00:00+00");
        finished(STATISTICS_NOT_COVERED, 930002, "2026-05-01 19:00:00+00", null);
        statisticsFor(STATISTICS_ONLY);
        statisticsFor(COMPLETE);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, updated_at) values (?, 930001, now())
                on conflict do nothing
                """, COMPLETE);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from fixture_statistics where fixture_id between 930001 and 930006");
        jdbcTemplate.update("delete from fixture_lineups where fixture_id between 930001 and 930006");
        jdbcTemplate.update("delete from fixtures where id between 930001 and 930006");
        jdbcTemplate.update("delete from seasons where id in (930001, 930002)");
        jdbcTemplate.update("delete from leagues where id = 930001");
        jdbcTemplate.update("delete from teams where id in (930001, 930002)");
    }

    private void finished(long id, long seasonId, String kickoff, String backfilledAt) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, details_backfilled_at, created_at, updated_at)
                overriding system value values (?, ?, ?, 930001, 930002, ?::timestamptz, 'FT', 'FINISHED',
                                                'Regular Season - 1', ?::timestamptz, now(), now())
                on conflict (id) do nothing
                """, id, id, seasonId, kickoff, backfilledAt);
    }

    private void statisticsFor(long fixtureId) {
        jdbcTemplate.update("""
                insert into fixture_statistics (fixture_id, team_id, possession, updated_at) values (?, 930001, 55, now())
                on conflict do nothing
                """, fixtureId);
    }

    private List<MissingFixtureDetails> ours() {
        return fixtureRepository.findFinishedMissingDetails(FixtureStatus.FINISHED, BEFORE, Limit.of(10_000)).stream()
                .filter(missing -> missing.fixtureApiId() >= 930001L && missing.fixtureApiId() <= 930006L)
                .toList();
    }

    @Test
    void onlyOldFinishedMatchesStillMissingACoveredPartAreQueuedNewestFirst() {
        assertThat(ours()).containsExactly(
                new MissingFixtureDetails(NOTHING_YET, true, true),
                new MissingFixtureDetails(STATISTICS_ONLY, false, true),
                new MissingFixtureDetails(STATISTICS_NOT_COVERED, false, true));
    }

    @Test
    void aMarkedMatchLeavesTheQueueEvenWithNothingFetched() {
        fixtureRepository.markDetailsBackfilled(NOTHING_YET, BEFORE);

        assertThat(ours()).extracting(MissingFixtureDetails::fixtureApiId)
                .containsExactly(STATISTICS_ONLY, STATISTICS_NOT_COVERED);
    }
}
