package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.StatsGrain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@IntegrationTest
class AdminPredictionSeriesIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("c0000000-0000-0000-0000-0000000005b1");
    private static final LocalDate DAY = LocalDate.of(2020, 3, 10);
    private static final OffsetDateTime PLACED = OffsetDateTime.parse("2020-03-10T12:30:00+01:00");
    private static final OffsetDateTime KICKOFF = OffsetDateTime.parse("2020-03-10T20:00:00+01:00");
    private static final OffsetDateTime SETTLED = OffsetDateTime.parse("2020-03-11T22:00:00+01:00");

    @Autowired
    AdminPredictionSeriesService seriesService;

    @Autowired
    AdminPlayerBetService betService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
    }

    @Test
    void betsCountOnTheDayPlaced_andSettlementsOnTheDaySettled() {
        insertMatchBet("EXACT_SCORE", 2, 1, null, null, "WON", "EXACT_HIT", 4);
        insertMatchBet("SCORER", null, null, null, null, "LOST", "MISS", 0);

        AdminPredictionSeries series = seriesService.series(DAY, DAY.plusDays(1), StatsGrain.DAY);

        assertThat(series.players()).isEqualTo(1);
        assertThat(series.days()).hasSize(2);
        AdminPredictionSeries.Day placed = series.days().getFirst();
        assertThat(placed.matchBets()).isEqualTo(2);
        assertThat(placed.players()).isEqualTo(1);
        assertThat(placed.newPlayers()).isEqualTo(1);
        assertThat(placed.settled()).isZero();
        AdminPredictionSeries.Day settled = series.days().get(1);
        assertThat(settled.settled()).isEqualTo(2);
        assertThat(settled.won()).isEqualTo(1);
        assertThat(settled.points()).isEqualTo(4);
        assertThat(series.hours().get(12)).isEqualTo(2);
        assertThat(series.weekdays().get(1)).as("10 March 2020 was a Tuesday").isEqualTo(2);
        assertThat(series.leadTimes())
                .contains(new AdminPredictionSeries.LeadTimeRow("UNDER_24H", 2));
        assertThat(series.betTypes()).extracting(AdminPredictionSeries.BetTypeRow::betType)
                .containsExactlyInAnyOrder("EXACT_SCORE", "SCORER");
        assertThat(series.topPlayers()).extracting(AdminPredictionSeries.PlayerRow::userId).containsExactly(PLAYER);
        assertThat(series.topFixtures()).singleElement()
                .satisfies(fixture -> assertThat(fixture.players()).isEqualTo(1));
    }

    @Test
    void perHour_betsCountInTheHourPlaced_andSettlementsInTheHourSettled() {
        insertMatchBet("EXACT_SCORE", 2, 1, null, null, "WON", "EXACT_HIT", 4);

        AdminPredictionSeries series = seriesService.series(DAY, DAY.plusDays(1), StatsGrain.HOUR);

        assertThat(series.grain()).isEqualTo(StatsGrain.HOUR);
        assertThat(series.days()).hasSize(48);
        assertThat(series.days().get(12).matchBets()).isEqualTo(1);
        assertThat(series.days().get(12).newPlayers()).isEqualTo(1);
        assertThat(series.days().get(24 + 22).settled()).isEqualTo(1);
        assertThat(series.days().stream().mapToLong(AdminPredictionSeries.Day::matchBets).sum()).isEqualTo(1);
    }

    @Test
    void perHour_aRangeLongerThanAWeek_fallsBackToDays() {
        AdminPredictionSeries series = seriesService.series(DAY, DAY.plusDays(7), StatsGrain.HOUR);

        assertThat(series.grain()).isEqualTo(StatsGrain.DAY);
        assertThat(series.days()).hasSize(8);
    }

    @Test
    void everyBetOfThePlayer_isListedWithItsPickNamed() {
        insertMatchBet("EXACT_SCORE", 2, 1, null, null, "WON", "EXACT_HIT", 4);
        insertMatchBet("SCORER", null, null, null, null, "LOST", "MISS", 0);
        insertMatchBet("CARDS", null, null, null, "TWO_TO_FOUR", "PENDING", null, 0);

        List<AdminPlayerBet> bets = betService.betsOf(PLAYER);

        assertThat(bets).extracting(AdminPlayerBet::betType, AdminPlayerBet::pick)
                .containsExactlyInAnyOrder(
                        tuple("EXACT_SCORE", "2:1"),
                        tuple("SCORER", AdminPlayerBetService.NOBODY),
                        tuple("CARDS", "TWO_TO_FOUR"));
        assertThat(betService.betsOf(UUID.randomUUID())).isEmpty();
    }

    private void insertMatchBet(String betType, Integer home, Integer away, Long player, String cards, String result,
                                String outcome, int points) {
        jdbcTemplate.update("""
                        insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                                      bet_type, predicted_home_goals, predicted_away_goals,
                                                      predicted_player_api_id, predicted_cards_bucket, result,
                                                      outcome, global_points, created_at, updated_at, settled_at,
                                                      kickoff_at)
                        values (?, ?, 'MATCH', 981301, 990001, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                UUID.randomUUID(), PLAYER, betType, home, away, player, cards, result, outcome, points, PLACED,
                PLACED, "PENDING".equals(result) ? null : SETTLED, KICKOFF);
    }
}
