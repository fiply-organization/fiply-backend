package com.fiply.predictions.internal;

import com.fiply.notifications.PushText;

import java.util.List;

final class RichPushTexts {

    private static final String KICKOFF_TITLE = "push_v2_kickoff_title";
    private static final String KICKOFF_PICK_BODY = "push_v2_kickoff_pick_body";
    private static final String KICKOFF_BODY = "push_v2_kickoff_body";
    private static final String GOAL_TITLE = "push_v2_goal_title";
    private static final String GOAL_BODY = "push_v2_goal_body";
    private static final String GOAL_PENALTY_BODY = "push_v2_goal_penalty_body";
    private static final String GOAL_OWN_BODY = "push_v2_goal_own_body";
    private static final String GOAL_MINUTE_BODY = "push_v2_goal_minute_body";
    private static final String SETTLED_TITLE = "push_v2_settled_title";
    private static final String SETTLED_WON_BODY = "push_v2_settled_won_body";
    private static final String SETTLED_PERFECT_BODY = "push_v2_settled_perfect_body";
    private static final String SETTLED_LOST_BODY = "push_v2_settled_lost_body";
    private static final String CANCELLED_TITLE = "push_v2_cancelled_title";
    private static final String CANCELLED_BODY = "push_v2_cancelled_body";
    private static final String POSTPONED_TITLE = "push_v2_postponed_title";
    private static final String POSTPONED_BODY = "push_v2_postponed_body";
    private static final String CORRECTED_TITLE = "push_v2_corrected_title";
    private static final String CORRECTED_BODY = "push_v2_corrected_body";
    private static final String LINEUPS_TITLE = "push_v2_lineups_title";
    private static final String LINEUPS_BODY = "push_v2_lineups_body";

    private RichPushTexts() {
    }

    static PushText kickoff(String home, String away, FixtureKickoffDetected.ScorePick pick) {
        if (unnamed(home, away)) {
            return null;
        }
        List<String> teams = List.of(home, away);
        if (pick == null) {
            return PushText.of(KICKOFF_TITLE, teams, KICKOFF_BODY, List.of());
        }
        return PushText.of(KICKOFF_TITLE, teams, KICKOFF_PICK_BODY,
                List.of(String.valueOf(pick.home()), String.valueOf(pick.away())));
    }

    static PushText goal(String home, String goalsHome, String goalsAway, String away, GoalMoment goal) {
        if (unnamed(home, away) || goal == null) {
            return null;
        }
        List<String> title = List.of(home, goalsHome, goalsAway, away);
        if (goal.scorer() == null) {
            return PushText.of(GOAL_TITLE, title, GOAL_MINUTE_BODY, List.of(goal.minute()));
        }
        String body = switch (goal.kind()) {
            case NORMAL -> GOAL_BODY;
            case PENALTY -> GOAL_PENALTY_BODY;
            case OWN -> GOAL_OWN_BODY;
        };
        return PushText.of(GOAL_TITLE, title, body, List.of(goal.minute(), goal.scorer()));
    }

    static PushText lineups(String home, String away) {
        if (unnamed(home, away)) {
            return null;
        }
        return PushText.of(LINEUPS_TITLE, List.of(home, away), LINEUPS_BODY, List.of(home, away));
    }

    static PushText postponed(String home, String away) {
        if (unnamed(home, away)) {
            return null;
        }
        return PushText.of(POSTPONED_TITLE, List.of(home, away), POSTPONED_BODY, List.of(home, away));
    }

    static PushText settled(String home, Integer goalsHome, Integer goalsAway, String away,
                            FixtureSettled.Settlement settlement) {
        if (unnamed(home, away)) {
            return null;
        }
        if (settlement.everythingVoided()) {
            return PushText.of(CANCELLED_TITLE, List.of(home, away), CANCELLED_BODY, List.of(home, away));
        }
        if (goalsHome == null || goalsAway == null) {
            return null;
        }
        String points = String.valueOf(settlement.points());
        if (settlement.corrected()) {
            return PushText.of(CORRECTED_TITLE, List.of(), CORRECTED_BODY,
                    List.of(home, String.valueOf(goalsHome), String.valueOf(goalsAway), away, points));
        }
        List<String> title = List.of(home, String.valueOf(goalsHome), String.valueOf(goalsAway), away);
        if (settlement.points() <= 0) {
            return PushText.of(SETTLED_TITLE, title, SETTLED_LOST_BODY, List.of());
        }
        if (settlement.perfect()) {
            return PushText.of(SETTLED_TITLE, title, SETTLED_PERFECT_BODY, List.of(points));
        }
        return PushText.of(SETTLED_TITLE, title, SETTLED_WON_BODY, List.of(points,
                String.valueOf(settlement.hits()), String.valueOf(settlement.scoredBets())));
    }

    private static boolean unnamed(String home, String away) {
        return home == null || home.isBlank() || away == null || away.isBlank();
    }
}
