package com.typer.leaderboard.internal.web;

import com.typer.leaderboard.internal.Leaderboard;
import com.typer.leaderboard.internal.LeaderboardQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Leaderboard", description = "Standings by total points, globally or inside a group.")
@RestController
@RequestMapping("/api/leaderboard")
@RequiredArgsConstructor
class LeaderboardController {

    private final LeaderboardQueryService queryService;

    @Operation(summary = "Standing by total points",
            description = "Without groupId this is the global standing, which only lists players who have "
                    + "scored at least once. With groupId it is that group's standing, where every member "
                    + "appears, players yet to score included, sitting on zero. Points are lifetime totals, "
                    + "unlike the per-match figures on the match ranking.")
    @ApiResponses({
            @ApiResponse(responseCode = "404", description = "No such group you belong to"),
            @ApiResponse(responseCode = "400", description = "Cursor was not issued by this endpoint")
    })
    @GetMapping
    Leaderboard standing(
            @Parameter(description = "Limit the standing to one of your groups; omit for the global one")
            @RequestParam(required = false) UUID groupId,
            @Parameter(description = "Rows per page, 20 by default and 100 at most")
            @RequestParam(required = false) Integer limit,
            @Parameter(description = "Opaque cursor from the previous page's nextCursor")
            @RequestParam(required = false) String cursor) {
        return queryService.standing(groupId, limit, cursor);
    }
}
