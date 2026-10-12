package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.PredictionHistory;
import com.fiply.predictions.internal.PredictionQueryService;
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

import java.util.UUID;

@Tag(name = "Prediction history")
@RestController
@RequestMapping("/api/users/{userId}/predictions")
@RequiredArgsConstructor
class PlayerPredictionsController {

    private final PredictionQueryService predictionQueryService;

    @Operation(summary = "Another player's settled predictions",
            description = "The same cards as my own history, carrying that player's picks and points. Only "
                    + "matches already settled are listed, and only a player who shares a group with the "
                    + "caller can be looked at; anybody else answers 404, the same as a player who does not "
                    + "exist. Newest kickoff first, with the same opaque cursor as my own history. Each row "
                    + "carries that player's bets one per market with outcome and points (bets) and, for "
                    + "comparing, the caller's own bets on the same match (viewerBets); looking at yourself "
                    + "leaves viewerBets null.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such player among the people you share a group with"),
            @ApiResponse(responseCode = "400", description = "Cursor is not one this endpoint issued")
    })
    @GetMapping
    PredictionHistory history(@Parameter(description = "The player whose predictions to list")
                              @PathVariable UUID userId,
                              @Parameter(description = "Only this competition's matches")
                              @RequestParam(required = false) Long leagueApiId,
                              @Parameter(description = "Only matches of this season year; with leagueApiId it is "
                                      + "one competition season, e.g. a finished one from GroupDetail.seasons",
                                      example = "2025")
                              @RequestParam(required = false) Integer season,
                              @Parameter(description = "Page size, 20 by default, 100 at most")
                              @RequestParam(required = false) Integer limit,
                              @Parameter(description = "Cursor from the previous page")
                              @RequestParam(required = false) String cursor) {
        return predictionQueryService.settledHistoryOf(userId, leagueApiId, season, limit, cursor);
    }
}
