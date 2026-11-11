package com.fiply.predictions.internal;

import com.fiply.football.FixtureEventInfo;
import com.fiply.football.MatchPeriod;

import java.util.List;
import java.util.Optional;

record GoalMoment(String minute, String scorer, Kind kind) {

    private static final String GOAL = "Goal";
    private static final String MISSED_PENALTY = "Missed Penalty";
    private static final String PENALTY = "Penalty";
    private static final String OWN_GOAL = "Own Goal";

    enum Kind { NORMAL, PENALTY, OWN }

    static Optional<GoalMoment> latest(List<FixtureEventInfo> timeline, int goalsOnTheBoard) {
        List<FixtureEventInfo> goals = timeline.stream().filter(GoalMoment::countsOnTheBoard).toList();
        if (goals.isEmpty() || goals.size() != goalsOnTheBoard) {
            return Optional.empty();
        }
        FixtureEventInfo last = goals.getLast();
        String scorer = last.playerName() == null || last.playerName().isBlank() ? null : last.playerName();
        return Optional.of(new GoalMoment(minute(last.minute(), last.extraMinute()), scorer, kindOf(last.detail())));
    }

    static Optional<GoalMoment> minuteOnly(Integer minute, Integer extraMinute) {
        if (minute == null) {
            return Optional.empty();
        }
        return Optional.of(new GoalMoment(minute(minute, extraMinute), null, Kind.NORMAL));
    }

    private static boolean countsOnTheBoard(FixtureEventInfo event) {
        return GOAL.equals(event.type()) && !MISSED_PENALTY.equals(event.detail())
                && event.period() != MatchPeriod.PENALTIES;
    }

    private static Kind kindOf(String detail) {
        if (PENALTY.equals(detail)) {
            return Kind.PENALTY;
        }
        return OWN_GOAL.equals(detail) ? Kind.OWN : Kind.NORMAL;
    }

    private static String minute(int minute, Integer extraMinute) {
        return extraMinute == null || extraMinute <= 0 ? String.valueOf(minute) : minute + "+" + extraMinute;
    }
}
