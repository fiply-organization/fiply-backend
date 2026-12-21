package com.fiply.scoring.internal.web;

import com.fiply.scoring.internal.ScoringService;
import com.fiply.scoring.internal.UnsettledMatch;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminScoringController {

    private final ScoringService scoringService;
    private final AdminActions adminActions;

    @Operation(summary = "Matches with bets still waiting for their points",
            description = "Matches that kicked off more than three hours ago and still have open bets, postponed "
                    + "ones aside, oldest first, at most 200. A finished one here missed its settlement and is "
                    + "settled with POST /api/admin/fixtures/{id}/settlement; any other status means the sync has "
                    + "not brought the result yet, and an abandoned match waits three days by design.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/fixtures/unsettled")
    List<UnsettledMatch> unsettled() {
        return scoringService.unsettledMatches();
    }

    @Operation(summary = "Settle a finished match again",
            description = "Runs the same settlement as the end of the match, for every bet on it. Settlement is "
                    + "idempotent, so bets already settled stay as they are and only those still open are settled. "
                    + "A match that has not finished yet is left alone.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Settled, or nothing to settle"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @PostMapping("/api/admin/fixtures/{fixtureId}/settlement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void settle(@Parameter(description = "API-Football fixture id", example = "1208021") @PathVariable long fixtureId) {
        scoringService.rescore(fixtureId);
        adminActions.record("SETTLE_FIXTURE", "FIXTURE", fixtureId, null);
    }
}
