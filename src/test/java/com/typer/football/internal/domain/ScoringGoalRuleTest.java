package com.typer.football.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ScoringGoalRuleTest {

    private static FixtureEvent event(String type, String detail) {
        return event(type, detail, null);
    }

    private static FixtureEvent event(String type, String detail, String comments) {
        return FixtureEvent.fromApi(null, 30, null, 2001L, 4001L, "Scorer", null, null, type, detail, comments);
    }

    @Test
    void aNormalGoalAndAConvertedPenaltyCount() {
        assertThat(event(FixtureEvent.TYPE_GOAL, "Normal Goal").isScoringGoal()).isTrue();
        assertThat(event(FixtureEvent.TYPE_GOAL, "Penalty").isScoringGoal()).isTrue();
    }

    @Test
    void anOwnGoalAndAMissedPenaltyDoNot() {
        assertThat(event(FixtureEvent.TYPE_GOAL, FixtureEvent.DETAIL_OWN_GOAL).isScoringGoal()).isFalse();
        assertThat(event(FixtureEvent.TYPE_GOAL, FixtureEvent.DETAIL_MISSED_PENALTY).isScoringGoal()).isFalse();
    }

    @Test
    void aGoalWithoutADetailCounts() {
        assertThat(event(FixtureEvent.TYPE_GOAL, null).isScoringGoal())
                .as("the aggregate queries read 'detail is null or detail not in (...)', so the entity must agree")
                .isTrue();
    }

    @Test
    void somethingThatIsNotAGoalNeverCounts() {
        assertThat(event(FixtureEvent.TYPE_CARD, "Yellow Card").isScoringGoal()).isFalse();
        assertThat(event("subst", "Substitution 1").isScoringGoal()).isFalse();
    }

    @Test
    void theExcludedDetailsAreTheOnesTheQueriesExclude() {
        assertThat(FixtureEvent.NON_SCORING_GOAL_DETAILS)
                .as("this set is bound into countSeasonGoals and countSeasonAssists, so it is the "
                        + "single definition the rule now has")
                .containsExactlyInAnyOrder(FixtureEvent.DETAIL_OWN_GOAL, FixtureEvent.DETAIL_MISSED_PENALTY);
    }

    @Test
    void aConvertedShootoutPenaltyDoesNotMakeAnyoneAScorer() {
        FixtureEvent shootout = event(FixtureEvent.TYPE_GOAL, "Penalty", "Penalty Shootout");

        assertThat(shootout.isShootout()).isTrue();
        assertThat(shootout.isScoringGoal())
                .as("bets settle on the 90-minute score, so a shootout conversion is not a goal in the match")
                .isFalse();
    }

    @Test
    void anExtraTimeGoalStillCounts() {
        assertThat(event(FixtureEvent.TYPE_GOAL, "Normal Goal", null).isScoringGoal()).isTrue();
        assertThat(event(FixtureEvent.TYPE_GOAL, "Normal Goal", "Goal Disallowed - offside").isShootout()).isFalse();
    }
}
