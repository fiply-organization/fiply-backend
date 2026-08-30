package com.typer.groups.internal.web;

import com.typer.groups.internal.GroupScoringRules;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "How this group scores. Global points never change with it: only the group's own "
        + "standings are counted by these numbers.")
record GroupScoringRulesView(
        @Schema(description = "False when the group scores by the default ruleset, so the screen can offer "
                + "\"back to default\" only where there is something to go back from")
        boolean custom,
        ScoringRulesView rules
) {

    static GroupScoringRulesView from(GroupScoringRules rules) {
        return new GroupScoringRulesView(rules.custom(), ScoringRulesView.from(rules.points()));
    }
}
