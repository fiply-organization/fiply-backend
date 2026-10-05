package com.typer.football.internal.sync;

import com.typer.IntegrationTest;
import com.typer.football.internal.client.dto.fixture.LineupDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/previous-season-seed.sql")
class CleanSheetBackfillIntegrationTest {

    private static final long PREVIOUS_SEASON = 910052L;
    private static final long ALPHA = 910051L;
    private static final long BETA = 910052L;
    private static final long OLD_HAND = 910051L;
    private static final long EARLY_BIRD = 910052L;

    @Autowired
    CleanSheetBackfillWriter writer;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void putTheSeedBack() {
        jdbcTemplate.update("delete from clean_sheet_backlog where season_id = ?", PREVIOUS_SEASON);
        jdbcTemplate.update("update player_statistics set clean_sheets = 0 where season_id = ?", PREVIOUS_SEASON);
        jdbcTemplate.update("update seasons set clean_sheets_counted_at = null where id = ?", PREVIOUS_SEASON);
    }

    private long queued(long fixtureApiId, int homeGoals, int awayGoals) {
        jdbcTemplate.update("""
                insert into clean_sheet_backlog (season_id, fixture_api_id, home_team_api_id, away_team_api_id,
                                                 home_goals, away_goals)
                values (?, ?, ?, ?, ?, ?)
                """, PREVIOUS_SEASON, fixtureApiId, ALPHA, BETA, homeGoals, awayGoals);
        return jdbcTemplate.queryForObject("select id from clean_sheet_backlog where fixture_api_id = ?",
                Long.class, fixtureApiId);
    }

    private static LineupDto startingEleven(long teamApiId, long playerApiId) {
        return new LineupDto(new LineupDto.Team(teamApiId, null, null, null), "4-4-2",
                List.of(new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(playerApiId, null, 9, "F", null))),
                List.of(), null);
    }

    private int cleanSheetsOf(long playerApiId) {
        return jdbcTemplate.queryForObject("""
                select s.clean_sheets from player_statistics s join players p on p.id = s.player_id
                where s.season_id = ? and p.api_id = ?
                """, Integer.class, PREVIOUS_SEASON, playerApiId);
    }

    private boolean seasonCounted() {
        return jdbcTemplate.queryForObject(
                "select clean_sheets_counted_at is not null from seasons where id = ?", Boolean.class, PREVIOUS_SEASON);
    }

    @Test
    void aMatchWithoutBothStartingElevensIsRetriedAndSkippedAfterThreeAttemptsNeverCountedAsZero() {
        long match = queued(990003L, 1, 0);

        writer.count(match, List.of());
        writer.count(match, List.of(startingEleven(ALPHA, OLD_HAND)));

        assertThat(seasonCounted())
                .as("an empty answer is missing data, not a match where nobody kept a clean sheet")
                .isFalse();
        assertThat(jdbcTemplate.queryForObject("select attempts from clean_sheet_backlog where id = ?",
                Integer.class, match)).isEqualTo(2);

        writer.failed(match, "provider error");

        assertThat(jdbcTemplate.queryForObject("select skipped from clean_sheet_backlog where id = ?",
                Boolean.class, match)).isTrue();
        assertThat(seasonCounted()).as("one lost match does not keep a whole league unknown").isTrue();
        assertThat(cleanSheetsOf(OLD_HAND)).isZero();
    }

    @Test
    void onlyTheStartersOfTheSideThatConcededNothingGetACleanSheetAndOnlyOnce() {
        long first = queued(990001L, 2, 0);
        long second = queued(990002L, 1, 1);
        List<LineupDto> firstLineups = List.of(startingEleven(ALPHA, OLD_HAND), startingEleven(BETA, EARLY_BIRD));

        writer.count(first, firstLineups);
        writer.count(first, firstLineups);

        assertThat(cleanSheetsOf(OLD_HAND)).as("Alpha won 2:0, and a second delivery adds nothing").isEqualTo(1);
        assertThat(cleanSheetsOf(EARLY_BIRD)).as("Beta conceded twice").isZero();
        assertThat(seasonCounted()).as("one match is still waiting").isFalse();

        writer.count(second, List.of(startingEleven(ALPHA, OLD_HAND), startingEleven(BETA, EARLY_BIRD)));

        assertThat(cleanSheetsOf(OLD_HAND)).isEqualTo(1);
        assertThat(seasonCounted())
                .as("with the queue empty the season's clean sheets are known, zeros included")
                .isTrue();
    }
}
