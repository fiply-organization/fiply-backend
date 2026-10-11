package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionAccuracy;
import com.fiply.predictions.internal.ProfileStats;
import com.fiply.predictions.internal.ProfileStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Profile stats")
@RestController
@RequestMapping("/api/users/{userId}/stats")
@RequiredArgsConstructor
class PlayerStatsController {

    private final ProfileStatsService profileStatsService;

    @Operation(summary = "Another player's lifetime numbers",
            description = "The same figures as my own profile, for any player, so a profile opens from the "
                    + "global ranking as well as from a group. A deleted account answers 404, the same as a "
                    + "player who does not exist. Settled bets stay for group mates only.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Unknown sport"),
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted")
    })
    @GetMapping
    ProfileStats stats(@Parameter(description = "The player to look at") @PathVariable UUID userId,
                       @Parameter(description = "Sport id; only \"football\" exists today")
                       @RequestParam(defaultValue = Sports.FOOTBALL) String sport) {
        Sports.requireKnown(sport);
        return profileStatsService.statsOf(userId);
    }

    @Operation(summary = "Another player's accuracy and points per competition",
            description = "The same rows as my own, for any player, as above.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Unknown sport"),
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted")
    })
    @GetMapping("/competitions")
    List<CompetitionAccuracy> competitions(@Parameter(description = "The player to look at") @PathVariable UUID userId,
                                           @Parameter(description = "Sport id; only \"football\" exists today")
                                           @RequestParam(defaultValue = Sports.FOOTBALL) String sport) {
        Sports.requireKnown(sport);
        return profileStatsService.competitionAccuracyOf(userId);
    }
}
