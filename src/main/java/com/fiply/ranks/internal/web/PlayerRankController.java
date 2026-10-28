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
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Rank")
@RestController
@RequestMapping("/api/users/{userId}/rank")
@RequiredArgsConstructor
class PlayerRankController {

    private final RankService rankService;

    @Operation(summary = "Another player's rank",
            description = "The same card as my own, for any player, so the rank opens from the global ranking "
                    + "as well as from a group. A deleted account answers 404, the same as a player who does "
                    + "not exist.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping
    RankView rank(@Parameter(description = "The player") @PathVariable UUID userId,
                  @Parameter(description = "Sport id; only \"football\" exists today")
                  @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.rankOf(userId, sport);
    }

    @Operation(summary = "How another player's rank changed over time")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping("/history")
    List<RankHistoryEntry> history(@Parameter(description = "The player") @PathVariable UUID userId,
                                   @Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.historyOf(userId, sport);
    }

    @Operation(summary = "Another player's rank over the last days")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted"),
            @ApiResponse(responseCode = "400", description = "Unknown sport, or days outside 1-90")
    })
    @GetMapping("/form")
    List<RankFormDay> form(@Parameter(description = "The player") @PathVariable UUID userId,
                           @Parameter(description = "Sport id; only \"football\" exists today")
                           @RequestParam(defaultValue = RankSport.FOOTBALL) String sport,
                           @Parameter(description = "How many days back, today included; 7 by default, "
                                   + "at most 90. Days of an earlier rank season show where the player stood in it")
                           @RequestParam(defaultValue = "7") @Min(1) @Max(90) int days) {
        return rankService.formOf(userId, sport, days);
    }

    @Operation(summary = "Another player's finished rank seasons")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player, or the account was deleted"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping("/seasons")
    List<RankSeasonResult> seasons(@Parameter(description = "The player") @PathVariable UUID userId,
                                   @Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.seasonsOf(userId, sport);
    }
}
