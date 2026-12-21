package com.fiply.football.internal;

import com.fiply.IntegrationTest;
import com.fiply.football.FootballApi;
import com.fiply.football.SeasonOutcome;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/season-outcome-seed.sql")
class SeasonOutcomeIntegrationTest {

    private static final long LEAGUE = 910011L;
    private static final long CUP = 910012L;
    private static final long DROP_LEAGUE = 910013L;
    private static final long CHAMPION = 910011L;
    private static final long RELEGATED = 910012L;
    private static final long SECOND = 910013L;
    private static final long PLAY_OFF = 910014L;
    private static final long DOWN_ONE = 910015L;
    private static final long DOWN_TWO = 910016L;

    @Autowired
    FootballApi footballApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void aSeasonPastItsEndDateWithAPostponedMatchStillToPlayIsNotOverYet() {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status,
                                      status, created_at, updated_at)
                overriding system value values (910091, 900091, 910011, 910013, 910012,
                                                timestamptz '2025-05-20 18:00:00+00', 'Regular Season - 30', 'PST',
                                                'POSTPONED', now(), now())
                on conflict (id) do nothing
                """);
        try {
            assertThat(footballApi.finishedSeasonOutcome(LEAGUE, 2025))
                    .as("the provider's end date has passed, but a match is still to be played")
                    .isEmpty();
        } finally {
            jdbcTemplate.update("delete from fixtures where id = 910091");
        }
    }

    @Test
    void aSeasonIsPlayedOutAtTheLastFinalWhistleEvenBeforeItsEndDate() {
        jdbcTemplate.update("update seasons set end_date = date '2099-06-30' where id = 910012");
        try {
            assertThat(footballApi.finishedSeasonOutcome(CUP, 2025))
                    .as("the outcome still waits for the provider's end date")
                    .isEmpty();
            assertThat(footballApi.seasonPlayedOut(CUP, 2025))
                    .as("but the final is played, so a late pick would already know the answer")
                    .isTrue();
        } finally {
            jdbcTemplate.update("update seasons set end_date = date '2025-06-30' where id = 910012");
        }
    }

    @Test
    void aSeasonWithAMatchStillToPlayIsNotPlayedOut() {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, round, api_status,
                                      status, created_at, updated_at)
                overriding system value values (910092, 900092, 910012, 910011, 910012,
                                                timestamptz '2025-05-20 18:00:00+00', 'Regular Season - 30', 'NS',
                                                'UPCOMING', now(), now())
                on conflict (id) do nothing
                """);
        try {
            assertThat(footballApi.seasonPlayedOut(CUP, 2025)).isFalse();
        } finally {
            jdbcTemplate.update("delete from fixtures where id = 910092");
        }
    }

    @Test
    void anUnknownSeasonIsNotPlayedOut() {
        assertThat(footballApi.seasonPlayedOut(910099L, 2025)).isFalse();
    }

    @Test
    void aLeagueIsWonAtTheTopOfItsTableAndLostAtTheBottom() {
        SeasonOutcome outcome = footballApi.finishedSeasonOutcome(LEAGUE, 2025).orElseThrow();

        assertThat(outcome.winnerTeamApiId()).isEqualTo(CHAMPION);
        assertThat(outcome.runnerUpTeamApiId())
                .as("second in a league is the second row of the table, not the one above the drop")
                .isEqualTo(SECOND);
        assertThat(outcome.relegatedTeamApiIds()).containsExactly(RELEGATED);
    }

    @Test
    void aCupIsWonInTheFinalEvenWhenTheFinalWentToPenalties() {
        SeasonOutcome outcome = footballApi.finishedSeasonOutcome(CUP, 2025).orElseThrow();

        assertThat(outcome.winnerTeamApiId())
                .as("the final ended level and was decided from the spot, so the score cannot name the "
                        + "winner and the provider's own winner flag has to")
                .isEqualTo(RELEGATED);
        assertThat(outcome.runnerUpTeamApiId())
                .as("second in a cup is whoever lost that same final, read from the same provider flag, "
                        + "so a shoot-out names both sides correctly")
                .isEqualTo(CHAMPION);
        assertThat(outcome.relegatedTeamApiIds())
                .as("a cup publishes no table, so there is no bottom side to relegate")
                .isEmpty();
    }

    @Test
    void anEarlierKnockoutRoundIsNotTheFinal() {
        SeasonOutcome outcome = footballApi.finishedSeasonOutcome(CUP, 2025).orElseThrow();

        assertThat(outcome.winnerTeamApiId())
                .as("the semi-final was won by the home side and kicked off first; only a round named "
                        + "\"Final\" decides the competition, and \"Semi-finals\" is not one")
                .isNotEqualTo(CHAMPION);
    }

    @Test
    void everySideRelegatedDirectlyGoesDownButThePlayOffSpotDoesNot() {
        SeasonOutcome outcome = footballApi.finishedSeasonOutcome(DROP_LEAGUE, 2025).orElseThrow();

        assertThat(outcome.relegatedTeamApiIds())
                .as("the play-off side sits in the relegation zone too, but the table cannot say whether it "
                        + "survived, so only the rows described like the bottom one count")
                .containsExactlyInAnyOrder(DOWN_ONE, DOWN_TWO)
                .doesNotContain(PLAY_OFF);
    }

    @Test
    void playersLevelAtTheTopOfABoardAllLeadIt() {
        SeasonOutcome outcome = footballApi.finishedSeasonOutcome(DROP_LEAGUE, 2025).orElseThrow();

        assertThat(outcome.topScorerApiIds())
                .as("two strikers on eighteen share the crown; fewer minutes no longer picks one of them")
                .containsExactlyInAnyOrder(910021L, 910022L);
        assertThat(outcome.topAssistsApiIds())
                .as("a player who moved clubs adds both halves of the season before the tie is judged")
                .containsExactlyInAnyOrder(910023L, 910024L);
    }
}
