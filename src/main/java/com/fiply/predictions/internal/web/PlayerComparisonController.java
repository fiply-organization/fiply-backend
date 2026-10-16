package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.PlayerComparison;
import com.fiply.predictions.internal.PlayerComparisonService;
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

@Tag(name = "Predictions", description = "Comparing yourself to somebody you play with.")
@RestController
@RequestMapping("/api/me/compare")
@RequiredArgsConstructor
class PlayerComparisonController {

    private final PlayerComparisonService comparisonService;
    private final PredictionQueryService predictionQueryService;

    @Operation(summary = "Compare lifetime numbers with another player",
            description = "Bets placed, accuracy and points, for you and for them. Only somebody you share "
                    + "a group with can be compared, and asking about anybody else answers 404 rather than "
                    + "admitting they exist.")
    @ApiResponse(responseCode = "404", description = "Not somebody you share a group with")
    @GetMapping("/{userId}")
    PlayerComparison compare(@Parameter(description = "The other player") @PathVariable UUID userId) {
        return comparisonService.compare(userId);
    }

    @Operation(summary = "Compare bets match by match in one competition season",
            description = "Every match of the competition season that has kicked off (live, finished or "
                    + "abandoned), newest kickoff first, whether or not "
                    + "either of you bet on it, so the sheet needs neither dates nor a call per match. Each row "
                    + "is the usual match card: prediction and bets are the other player's, viewerBets are "
                    + "yours, and a side that did not bet has an empty list. Betting closes at kickoff, so "
                    + "nothing can be copied any more; until a match is settled its bets read PENDING with "
                    + "outcome and points null. Works for past seasons as long as "
                    + "their matches were synced while current. Only somebody you share a group with can be "
                    + "compared; anybody else answers 404. total counts the matches that have kicked off, and the cursor "
                    + "is opaque: pass back what the previous page returned, with the same filters.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Not somebody you share a group with"),
            @ApiResponse(responseCode = "400", description = "Cursor is not one this endpoint issued")
    })
    @GetMapping("/{userId}/fixtures")
    PredictionHistory comparedFixtures(
            @Parameter(description = "The other player") @PathVariable UUID userId,
            @Parameter(description = "Competition apiId") @RequestParam long leagueApiId,
            @Parameter(description = "Season year, e.g. a finished one from GroupDetail.seasons", example = "2025")
            @RequestParam int season,
            @Parameter(description = "Page size, 20 by default, 100 at most") @RequestParam(required = false)
            Integer limit,
            @Parameter(description = "Cursor from the previous page") @RequestParam(required = false)
            String cursor) {
        return predictionQueryService.comparedFixtures(userId, leagueApiId, season, limit, cursor);
    }
}
