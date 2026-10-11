package com.fiply.groups.internal.web;

import com.fiply.groups.GroupsApi;
import com.fiply.groups.RulesetPoints;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Scoring rules", description = "What a hit is worth.")
@RestController
@RequestMapping("/api/scoring-rules")
@RequiredArgsConstructor
@SecurityRequirements
class ScoringRulesController {

    private final GroupsApi groupsApi;

    @Operation(summary = "How points are awarded",
            description = "Read from the server rather than written into the app, so the screen explaining the "
                    + "rules cannot drift from the code that applies them. The same in every group, and nothing "
                    + "in the API changes it. Public: the answer is the same for everybody and says nothing "
                    + "about who is asking.")
    @GetMapping
    ScoringRulesView rules() {
        return ScoringRulesView.from(groupsApi.defaultRuleset());
    }
}
