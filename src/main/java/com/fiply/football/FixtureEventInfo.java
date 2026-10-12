package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A single match event for the timeline.")
public record FixtureEventInfo(
        @Schema(description = "Minute of the match") int minute,
        @Schema(description = "Added time on top of the minute, null when none") Integer extraMinute,
        @Schema(description = "apiId of the team the event belongs to") long teamApiId,
        Long playerApiId,
        String playerName,
        @Schema(description = "Assisting player for goals, substituted-in player for substitutions") Long assistPlayerApiId,
        String assistName,
        @Schema(description = "Raw API-Football event type: Goal/Card/subst/Var", example = "Goal") String type,
        @Schema(description = "Raw API-Football detail, e.g. Normal Goal, Yellow Card, Own Goal. "
                + "Passed on unchanged and not a closed list, so a client needs a fallback for a value it does not "
                + "know. With type Var the two World Cups (2022, 2026) sent Goal cancelled, Penalty confirmed, "
                + "Penalty cancelled, Goal confirmed, Card upgrade, Card reviewed and Goal Disallowed - offside; "
                + "a cancelled goal almost always comes as Goal cancelled, without the reason") String detail,
        @Schema(description = "Part of the match the event belongs to. PENALTIES are the shoot-out: those kicks "
                + "decide who goes through and never change the score, and they come in the order they were "
                + "taken, after every other event") MatchPeriod period
) {
}
