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
            description = "The current rank season, or the one that just ended during the July break. A player is "
                    + "unranked until 15 match bets of the season are settled; until then progress counts them.")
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

    @Operation(summary = "My rank over the last seven days",
            description = "Seven entries, oldest first, each the tier and bar at the end of that day; a day "
                    + "without settled bets repeats the day before, and a day outside the season has neither.")
    @ApiResponse(responseCode = "400", description = "Unknown sport")
    @GetMapping("/form")
    List<RankFormDay> form(@Parameter(description = "Sport id; only \"football\" exists today")
                           @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.myForm(sport);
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
