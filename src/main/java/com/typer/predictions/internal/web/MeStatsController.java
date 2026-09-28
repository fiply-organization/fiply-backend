package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionAccuracy;
import com.typer.predictions.internal.ProfileStats;
import com.typer.predictions.internal.ProfileStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Profile stats", description = "How the signed-in player is doing: lifetime totals and accuracy "
        + "per competition. Accuracy is the points earned divided by the most the settled bets could have "
        + "earned, and leaves cancelled matches out, so a match that never happened cannot drag it down.")
@RestController
@RequestMapping("/api/me/stats")
@RequiredArgsConstructor
class MeStatsController {

    private final ProfileStatsService profileStatsService;

    @Operation(summary = "My lifetime numbers")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping
    ProfileStats stats(@Parameter(description = "Sport id; only \"football\" exists today")
                       @RequestParam(defaultValue = Sports.FOOTBALL) String sport) {
        Sports.requireKnown(sport);
        return profileStatsService.stats();
    }

    @Operation(summary = "My accuracy per competition",
            description = "One row per competition the player has a settled bet in, best first. Competitions "
                    + "with nothing settled yet are left out rather than shown at zero.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping("/competitions")
    List<CompetitionAccuracy> competitions(@Parameter(description = "Sport id; only \"football\" exists today")
                                           @RequestParam(defaultValue = Sports.FOOTBALL) String sport) {
        Sports.requireKnown(sport);
        return profileStatsService.competitionAccuracy();
    }
}
