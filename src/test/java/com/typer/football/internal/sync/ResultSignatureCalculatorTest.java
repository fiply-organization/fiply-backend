package com.typer.football.internal.sync;

import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.FixtureEvent;
import com.typer.football.internal.domain.League;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.Team;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ResultSignatureCalculatorTest {

    private final ResultSignatureCalculator calculator = new ResultSignatureCalculator();
    private final Fixture fixture = sampleFixture();

    private static Fixture sampleFixture() {
        League league = League.fromApi(1001L, "League", "League", null, "Mockland", null, null);
        Season season = Season.fromApi(league, 2026, null, null, true);
        Team home = Team.fromApi(2001L, "Home", null, null);
        Team away = Team.fromApi(2002L, "Away", null, null);
        return Fixture.fromApi(9001L, season, home, away, OffsetDateTime.now(), null);
    }

    private FixtureEvent goal(long playerApiId, Long assistApiId) {
        return FixtureEvent.fromApi(fixture, 10, null, 2001L, playerApiId, "Player",
                assistApiId, assistApiId != null ? "Assist" : null, "Goal", "Normal Goal");
    }

    private FixtureEvent card(long playerApiId) {
        return FixtureEvent.fromApi(fixture, 30, null, 2001L, playerApiId, "Player",
                null, null, "Card", "Yellow Card");
    }

    @Test
    void sameInput_producesSameSignature() {
        List<FixtureEvent> events = List.of(goal(4003L, 4002L), card(4001L));

        assertThat(calculator.compute(2, 1, events))
                .isEqualTo(calculator.compute(2, 1, events));
    }

    @Test
    void eventOrder_doesNotChangeSignature() {
        FixtureEvent first = goal(4003L, 4002L);
        FixtureEvent second = goal(4102L, null);

        assertThat(calculator.compute(2, 1, List.of(first, second)))
                .isEqualTo(calculator.compute(2, 1, List.of(second, first)));
    }

    @Test
    void changedGoals_changeSignature() {
        List<FixtureEvent> events = List.of(goal(4003L, 4002L));

        assertThat(calculator.compute(2, 1, events))
                .isNotEqualTo(calculator.compute(2, 2, events));
    }

    @Test
    void changedScorer_changesSignature() {
        assertThat(calculator.compute(1, 0, List.of(goal(4003L, null))))
                .isNotEqualTo(calculator.compute(1, 0, List.of(goal(4004L, null))));
    }

    @Test
    void ownGoal_doesNotAffectScorerPart() {
        FixtureEvent ownGoal = FixtureEvent.fromApi(fixture, 50, null, 2001L, 4002L, "Player",
                null, null, "Goal", "Own Goal");

        assertThat(calculator.compute(1, 0, List.of(goal(4003L, null), ownGoal)))
                .isEqualTo(calculator.compute(1, 0, List.of(goal(4003L, null))));
    }

    @Test
    void extraCard_changesSignature() {
        assertThat(calculator.compute(1, 0, List.of(goal(4003L, null))))
                .isNotEqualTo(calculator.compute(1, 0, List.of(goal(4003L, null), card(4001L))));
    }
}
