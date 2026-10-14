package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.MatchRanking;
import com.fiply.predictions.internal.MatchRankingService;
import com.fiply.predictions.internal.MyPrediction;
import com.fiply.predictions.internal.PredictionComparison;
import com.fiply.predictions.internal.PredictionComparisonService;
import com.fiply.predictions.internal.PredictionCommandService;
import com.fiply.predictions.internal.PredictionDistribution;
import com.fiply.predictions.internal.PredictionDistributionService;
import com.fiply.predictions.internal.PredictionQueryService;
import com.fiply.predictions.internal.PredictionResultView;
import com.fiply.predictions.internal.PredictionSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Predictions", description = "Placing and reading match predictions: exact score plus scorer/assist/cards bonuses.")
@RestController
@RequestMapping("/api/fixtures/{fixtureId}")
@RequiredArgsConstructor
class PredictionController {

    private final PredictionCommandService commandService;
    private final PredictionQueryService queryService;
    private final PredictionDistributionService distributionService;
    private final MatchRankingService rankingService;
    private final PredictionComparisonService comparisonService;

    @Operation(summary = "Compare another player's bets with your own",
            description = "Both sides of the head-to-head sheet, ready to render: the tapped player on the "
                    + "left, you on the right, one row per market either of you bet on. This is the only "
                    + "endpoint that reveals someone else's bets, so two rules gate it and both are "
                    + "enforced here rather than by the client: predictions must have locked, and the other "
                    + "player must share a group with you. While the match is still being played there are "
                    + "no points yet, so points and outcome are null on both sides.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "Predictions have not locked yet, so nobody may see another player's bets"),
            @ApiResponse(responseCode = "404", description = "Fixture not found, or no such player in any of your groups")
    })
    @GetMapping("/predictions/compare/{userId}")
    PredictionComparison compare(
            @Parameter(description = "Fixture apiId") @PathVariable long fixtureId,
            @Parameter(description = "The other player, from a ranking row") @PathVariable UUID userId) {
        return comparisonService.compare(fixtureId, userId);
    }

    @Operation(summary = "Match ranking among the people you play with",
            description = "Everyone you share a group with who bet on this match, ordered by the points that "
                    + "match alone gave them. Two rules narrow it: nothing is shown before predictions lock at "
                    + "kickoff, and the ranking is for participants, so a player who placed no bet on this match "
                    + "gets an empty list rather than an error. Points here are from this match only, never the "
                    + "player's total.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Fixture not found"),
            @ApiResponse(responseCode = "400", description = "Cursor was not issued by this endpoint")
    })
    @GetMapping("/ranking")
    MatchRanking ranking(
            @Parameter(description = "Fixture apiId") @PathVariable long fixtureId,
            @Parameter(description = "Rows per page, 20 by default and 100 at most")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "Opaque cursor from the previous page's nextCursor")
            @RequestParam(required = false) String cursor) {
        return rankingService.ranking(fixtureId, limit, cursor);
    }

    @Operation(summary = "How everyone bet on this match",
            description = "The three most popular options per bet type, with counts and percentages, plus a live "
                    + "flag on whatever the match currently says. Hidden until predictions lock at kickoff: before "
                    + "that this returns locked=false and no markets rather than an error, since nobody may see "
                    + "another player's bet while it can still be copied. A market nobody bet on is left out.")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @GetMapping("/predictions/distribution")
    PredictionDistribution distribution(
            @Parameter(description = "Fixture apiId") @PathVariable long fixtureId,
            @Parameter(description = "Reserved for group-scoped popularity. Accepted and currently ignored: "
                    + "the figures are global, and the parameter is here so narrowing the scope later does not "
                    + "break clients")
            @RequestParam(required = false) UUID groupId) {
        return distributionService.distribution(fixtureId, groupId);
    }

    @Operation(summary = "Save (upsert) a match prediction",
            description = "Places or changes the user's bets for the fixture. All four bets are independent, "
                    + "so a scorer without a score is a valid save. A bet left out of the body stays as it "
                    + "was: a bet can be changed until kickoff but never withdrawn. The two score fields "
                    + "travel together and at least one bet has to be present.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Fixture not found"),
            @ApiResponse(responseCode = "409", description = "Fixture is locked, kickoff passed or it is not upcoming (reason PREDICTION_LOCKED), or two saves raced and this one should be retried (reason CONCURRENT_UPDATE), or the caller has not chosen a nickname yet (reason NICKNAME_REQUIRED)"),
            @ApiResponse(responseCode = "422", description = "Scorer/assist player is not in either team's squad"),
            @ApiResponse(responseCode = "400", description = "Half a score, no bet at all, or a value out of range")
    })
    @PutMapping("/prediction")
    PredictionSummary savePrediction(@Parameter(description = "Fixture apiId") @PathVariable long fixtureId,
                                     @Valid @RequestBody SavePredictionRequest request) {
        return commandService.savePrediction(fixtureId, request.toCommand());
    }

    @Operation(summary = "My prediction for a fixture",
            description = "The user's current bets, lock state and the groups this prediction counts in. Always returns 200 (empty bets when none placed).")
    @ApiResponse(responseCode = "404", description = "Fixture not found")
    @GetMapping("/my-prediction")
    MyPrediction myPrediction(@Parameter(description = "Fixture apiId") @PathVariable long fixtureId) {
        return queryService.myPrediction(fixtureId);
    }

    @Operation(summary = "Prediction result after settlement",
            description = "Per-bet outcome and total points. Scoring is the same in every group, so there is "
                    + "nothing per group to add. Available only after the match is settled.")
    @ApiResponse(responseCode = "404", description = "Fixture not found, or the match is not settled yet")
    @GetMapping("/prediction/result")
    PredictionResultView predictionResult(@Parameter(description = "Fixture apiId") @PathVariable long fixtureId) {
        return queryService.predictionResult(fixtureId);
    }
}
