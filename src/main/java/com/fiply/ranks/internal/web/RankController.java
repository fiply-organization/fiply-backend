package com.fiply.ranks.internal.web;

import com.fiply.ranks.internal.RankFormDay;
import com.fiply.ranks.internal.RankHistoryEntry;
import com.fiply.ranks.internal.RankSeasonResult;
import com.fiply.ranks.internal.RankService;
import com.fiply.ranks.internal.RankSport;
import com.fiply.ranks.internal.RankView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Rank", description = "Where the player stands on the ladder and how they got there. The rank is per "
        + "sport and per rank season, reset in full every season, and moves with the player's own accuracy over "
        + "their latest settled match bets (the rank window, windowSize of them), so it can fall as well as rise.")
@RestController
@RequestMapping("/api/me/rank")
@RequiredArgsConstructor
class RankController {

    private final RankService rankService;

    @Operation(summary = "My rank",
            description = "The current act of the rank season, or the one that just ended during a break. A player is "
                    + "unranked until 15 match bets of the act are settled (act 2 carries the act 1 rank over from its first "
                    + "bet); until then progress counts them.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping
    RankView rank(@Parameter(description = "Sport id; only \"football\" exists today")
                  @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.myRank(sport);
    }

    @Operation(summary = "How my rank changed over time",
            description = "Newest first, one row per tier change in either direction, across seasons; every "
                    + "season opens with its own FIRST. Matches that left the tier alone are not recorded.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping("/history")
    List<RankHistoryEntry> history(@Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.myHistory(sport);
    }

    @Operation(summary = "My rank over the last days",
            description = "One entry per day, oldest first, each the tier and bar at the end of that day in the rank "
                    + "season the day belongs to; a day without settled bets repeats the day before, and a day of "
                    + "a break has neither.")
    @ApiResponse(responseCode = "400", description = "Unknown sport, or days outside 1-90")
    @GetMapping("/form")
    List<RankFormDay> form(@Parameter(description = "Sport id; only \"football\" exists today")
                           @RequestParam(defaultValue = RankSport.FOOTBALL) String sport,
                           @Parameter(description = "How many days back, today included; 7 by default, "
                                   + "at most 90. Days of an earlier rank season show where the player stood in it")
                           @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return rankService.myForm(sport, days);
    }

    @Operation(summary = "My finished rank seasons",
            description = "Newest first, each with the tier the player ended it on and the highest one reached. "
                    + "A season is final four days after it ends; seasons without a single bet are left out.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping("/seasons")
    List<RankSeasonResult> seasons(@Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.mySeasons(sport);
    }
}
