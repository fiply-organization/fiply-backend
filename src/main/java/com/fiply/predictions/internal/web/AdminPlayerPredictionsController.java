package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.AdminPlayerBet;
import com.fiply.predictions.internal.AdminPlayerBetService;
import com.fiply.predictions.internal.PredictionHistory;
import com.fiply.predictions.internal.PredictionQueryService;
import com.fiply.predictions.internal.SeasonMarketRow;
import com.fiply.predictions.internal.SeasonMarketService;
import com.fiply.predictions.internal.SeasonMarketView;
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

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin/users/{userId}")
@RequiredArgsConstructor
class AdminPlayerPredictionsController {

    private final PredictionQueryService queryService;
    private final AdminPlayerBetService betService;
    private final SeasonMarketService seasonMarketService;

    @Operation(summary = "A player's match bets",
            description = "The player's own prediction history, as GET /api/me/predictions shows it to them, "
                    + "bets still open included: for answering \"my points are wrong\". An unknown account reads "
                    + "as an empty history.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Cursor is not one this endpoint issued"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/predictions")
    PredictionHistory history(@Parameter(description = "Account id") @PathVariable UUID userId,
                              @Parameter(description = "Only this competition's matches")
                              @RequestParam(required = false) Long leagueApiId,
                              @Parameter(description = "Only matches of this season year", example = "2025")
                              @RequestParam(required = false) Integer season,
                              @Parameter(description = "true: only matches whose kickoff has passed")
                              @RequestParam(required = false) Boolean started,
                              @Parameter(description = "Page size, 20 by default, 100 at most")
                              @RequestParam(required = false) Integer limit,
                              @Parameter(description = "Cursor from the previous page")
                              @RequestParam(required = false) String cursor) {
        return queryService.historyOf(userId, leagueApiId, season, started, limit, cursor);
    }

    @Operation(summary = "Every bet of a player",
            description = "All the player's match bets and season-long picks, one row per bet as stored, newest "
                    + "match first, open bets included, with the match, the pick named for reading and the "
                    + "settlement. A pick of nobody reads NOBODY. An unknown account reads as an empty list.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/bets")
    List<AdminPlayerBet> bets(@Parameter(description = "Account id") @PathVariable UUID userId) {
        return betService.betsOf(userId);
    }

    @Operation(summary = "A player's season-long picks, per competition",
            description = "The rows of the player's season-long tab, as GET /api/me/season-markets shows them.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/season-markets")
    List<SeasonMarketRow> seasonCompetitions(@Parameter(description = "Account id") @PathVariable UUID userId) {
        return seasonMarketService.competitionsOf(userId);
    }

    @Operation(summary = "A player's season-long picks in one competition",
            description = "Every market with the player's pick, also while picks are still open, which other "
                    + "players never see.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "Unknown competition or no current season")
    })
    @GetMapping("/season-markets/{competitionId}")
    SeasonMarketView.Summary seasonMarkets(@Parameter(description = "Account id") @PathVariable UUID userId,
                                           @Parameter(description = "Competition apiId")
                                           @PathVariable long competitionId) {
        return seasonMarketService.marketsOf(userId, competitionId);
    }
}
