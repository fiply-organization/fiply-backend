package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.PredictionHistory;
import com.fiply.predictions.internal.PredictionQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Prediction history", description = "Matches the signed-in player has bet on, newest kickoff "
        + "first. Season markets are not here; they live under /api/me/season-markets, which lists them per "
        + "competition instead of per date.")
@RestController
@RequestMapping("/api/me/predictions")
@RequiredArgsConstructor
class MePredictionsController {

    private final PredictionQueryService predictionQueryService;

    @Operation(summary = "My prediction history",
            description = "Ordered by kickoff, most recent first, so a match typed a week ahead still shows "
                    + "up on the day it is played. Each row carries the bets one per market with their "
                    + "outcome and points (bets), so the list needs no call per match. The cursor is opaque; "
                    + "pass back what the previous page returned, with the same filters.")
    @ApiResponse(responseCode = "400", description = "Cursor is not one this endpoint issued")
    @GetMapping
    PredictionHistory history(@Parameter(description = "Only this competition's matches")
                              @RequestParam(required = false) Long leagueApiId,
                              @Parameter(description = "Only matches of this season year; with leagueApiId it is "
                                      + "one competition season", example = "2025")
                              @RequestParam(required = false) Integer season,
                              @Parameter(description = "true: only matches whose kickoff has passed, so live and "
                                      + "finished ones (and any called off after kickoff), never the ones still "
                                      + "to come. total counts the same filtered matches. Left out or false: "
                                      + "everything")
                              @RequestParam(required = false) Boolean started,
                              @Parameter(description = "Page size, 20 by default, 100 at most")
                              @RequestParam(required = false) Integer limit,
                              @Parameter(description = "Cursor from the previous page")
                              @RequestParam(required = false) String cursor) {
        return predictionQueryService.history(leagueApiId, season, started, limit, cursor);
    }
}
