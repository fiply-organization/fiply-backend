package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.SeasonMarketRow;
import com.fiply.predictions.internal.SeasonMarketService;
import com.fiply.predictions.internal.SeasonMarketView;
import com.fiply.predictions.internal.SeasonPicksSummary;
import com.fiply.predictions.internal.SeasonPredictionCommandService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Season markets", description = "Season-long markets of a competition: winner, relegation, "
        + "top scorer, top assists and clean sheets.")
@RestController
@RequiredArgsConstructor
class SeasonMarketController {

    private final SeasonMarketService marketService;
    private final SeasonPredictionCommandService commandService;

    @Operation(summary = "My season-long tab",
            description = "One row per competition with a current season: how many of its markets the caller "
                    + "has picked and when picks close. This is the season-long counterpart of the per-day "
                    + "match counters, kept separate because season markets have nothing to do with a day.")
    @GetMapping("/api/me/season-markets")
    List<SeasonMarketRow> myCompetitions() {
        return marketService.myCompetitions();
    }

    @Operation(summary = "Season markets of a competition",
            description = "Every market offered for the current season, with the caller's pick and, once the "
                    + "season is settled, the actual winner and the points it earned. Markets that cannot be "
                    + "settled here are not listed, so this response is the only source of truth about what "
                    + "is on offer: a league offers six (no runner-up, a league plays no final), a cup six because "
                    + "it relegates nobody (a World Cup included, its groups lead to a final), a competition of "
                    + "groups alone with no knockout four because rank restarts in every group, and a "
                    + "European competition with a league phase eight. Once picks close each market also carries "
                    + "how everyone else picked it. Each market has its own deadline: most close when the season "
                    + "starts, a European competition's close with the first league-phase kickoff, and its two "
                    + "final markets stay UPCOMING until the knockout play-offs end, then close with the first "
                    + "last-16 kickoff.")
    @ApiResponse(responseCode = "404", description = "Competition unknown or without a current season")
    @GetMapping("/api/competitions/{competitionId}/season-markets")
    SeasonMarketView.Summary markets(@Parameter(description = "Competition apiId") @PathVariable long competitionId) {
        return marketService.markets(competitionId);
    }

    @Operation(summary = "Save season picks",
            description = "One request per competition, matching the single save button on the screen. Sending "
                    + "a market replaces the previous pick for it; a market left out keeps its pick, because a "
                    + "pick can be changed while its market is open but never withdrawn, and a closed market "
                    + "could not be sent at all. The whole request is rejected if any single pick is invalid, "
                    + "so nobody ends up with half their picks stored.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "Competition unknown or without a current season"),
            @ApiResponse(responseCode = "409", description = "A market in the request is closed (reason "
                    + "MARKET_CLOSED), or is UPCOMING and does not take picks yet (reason MARKET_NOT_OPEN), or the "
                    + "caller has not chosen a nickname yet (reason NICKNAME_REQUIRED)"),
            @ApiResponse(responseCode = "422", description = "A market is not offered here, repeats, or the "
                    + "candidate does not play this season; or, with reason CONTRADICTORY_PICKS, the picks after "
                    + "this save name one club in two markets that exclude each other. That is the whole list: "
                    + "COMPETITION_WINNER with RUNNER_UP, COMPETITION_WINNER with WORST_RELEGATED, and "
                    + "LEAGUE_PHASE_WINNER with LEAGUE_PHASE_LAST (RUNNER_UP and WORST_RELEGATED are never "
                    + "offered together). A champion may also win the league phase, and player markets "
                    + "exclude nothing: one player can be picked for all four. The check covers the picks "
                    + "already saved, not only the request. Send only the markets the GET above listed"),
            @ApiResponse(responseCode = "400", description = "Empty or malformed pick list")
    })
    @PutMapping("/api/competitions/{competitionId}/season-predictions")
    SeasonPicksSummary savePicks(@Parameter(description = "Competition apiId") @PathVariable long competitionId,
                                 @Valid @RequestBody SaveSeasonPicksRequest request) {
        return commandService.savePicks(competitionId, request.toCommand());
    }
}
