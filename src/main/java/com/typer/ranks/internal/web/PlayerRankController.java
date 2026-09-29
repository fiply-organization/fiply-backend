package com.typer.ranks.internal.web;

import com.typer.ranks.internal.RankFormDay;
import com.typer.ranks.internal.RankHistoryEntry;
import com.typer.ranks.internal.RankSeasonResult;
import com.typer.ranks.internal.RankService;
import com.typer.ranks.internal.RankSport;
import com.typer.ranks.internal.RankView;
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

@Tag(name = "Rank")
@RestController
@RequestMapping("/api/users/{userId}/rank")
@RequiredArgsConstructor
class PlayerRankController {

    private final RankService rankService;

    @Operation(summary = "Another player's rank",
            description = "The same card as my own. Only a player who shares a group with the caller can be looked "
                    + "at; anybody else answers 404, the same as a player who does not exist.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player among the people you share a group with"),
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
            @ApiResponse(responseCode = "404", description = "No such player among the people you share a group with"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping("/history")
    List<RankHistoryEntry> history(@Parameter(description = "The player") @PathVariable UUID userId,
                                   @Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.historyOf(userId, sport);
    }

    @Operation(summary = "Another player's rank over the last seven days")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player among the people you share a group with"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping("/form")
    List<RankFormDay> form(@Parameter(description = "The player") @PathVariable UUID userId,
                           @Parameter(description = "Sport id; only \"football\" exists today")
                           @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.formOf(userId, sport);
    }

    @Operation(summary = "Another player's finished rank seasons")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player among the people you share a group with"),
            @ApiResponse(responseCode = "400", description = "Unknown sport")
    })
    @GetMapping("/seasons")
    List<RankSeasonResult> seasons(@Parameter(description = "The player") @PathVariable UUID userId,
                                   @Parameter(description = "Sport id; only \"football\" exists today")
                                   @RequestParam(defaultValue = RankSport.FOOTBALL) String sport) {
        return rankService.seasonsOf(userId, sport);
    }
}
