package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionAccuracy;
import com.typer.predictions.internal.ProfileStats;
import com.typer.predictions.internal.ProfileStatsService;
import com.typer.predictions.internal.UnknownSportException;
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
        + "per competition. Accuracy counts bets, not matches, and leaves cancelled matches out of the "
        + "denominator, so a match that never happened cannot drag the number down.")
@RestController
@RequestMapping("/api/me/stats")
@RequiredArgsConstructor
class MeStatsController {

    private static final String FOOTBALL = "football";

    private final ProfileStatsService profileStatsService;

    @Operation(summary = "My lifetime numbers")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping
    ProfileStats stats(@Parameter(description = "Sport id; only \"football\" exists today")
                       @RequestParam(defaultValue = FOOTBALL) String sport) {
        requireKnownSport(sport);
        return profileStatsService.stats();
    }

    @Operation(summary = "My accuracy per competition",
            description = "One row per competition the player has a settled bet in, best first. Competitions "
                    + "with nothing settled yet are left out rather than shown at zero.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping("/competitions")
    List<CompetitionAccuracy> competitions(@Parameter(description = "Sport id; only \"football\" exists today")
                                           @RequestParam(defaultValue = FOOTBALL) String sport) {
        requireKnownSport(sport);
        return profileStatsService.competitionAccuracy();
    }

    private static void requireKnownSport(String sport) {
        if (!FOOTBALL.equals(sport)) {
            throw new UnknownSportException("Unknown sport: " + sport);
        }
    }
}
